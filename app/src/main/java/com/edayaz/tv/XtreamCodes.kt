package com.edayaz.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

internal object XtreamCodes {
    fun fetchLiveChannels(server: String, username: String, password: String): List<TvChannel> {
        require(username.isNotBlank() && password.isNotBlank()) { "Kullanıcı adı ve parola gerekli." }
        val parsed = URI(server.trim().trimEnd('/'))
        require(parsed.scheme in listOf("http", "https") && !parsed.host.isNullOrBlank()) {
            "Sunucu adresi http:// veya https:// ile başlamalı."
        }
        require(parsed.rawQuery.isNullOrBlank() && parsed.rawFragment.isNullOrBlank() && parsed.userInfo.isNullOrBlank()) {
            "Sunucu alanına yalnızca ana adresi girin; kullanıcı bilgilerini ayrı alanlara yazın."
        }
        val base = parsed.toASCIIString().trimEnd('/')
        val user = URLEncoder.encode(username.trim(), "UTF-8")
        val pass = URLEncoder.encode(password, "UTF-8")

        fun request(action: String): JSONArray {
            val endpoint = "$base/player_api.php?username=$user&password=$pass&action=$action"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("User-Agent", "EDAYAZ-TV/1.0 (Android)")
                setRequestProperty("Accept", "application/json")
            }
            val payload = try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                require(code in 200..299) { "Xtream sunucusu HTTP $code yanıtı verdi." }
                require(body.length <= 30_000_000) { "Sunucu yanıtı beklenenden büyük." }
                body
            } finally {
                connection.disconnect()
            }
            val trimmed = payload.trim()
            if (trimmed.startsWith("{")) {
                val errorObject = JSONObject(trimmed)
                val userInfo = errorObject.optJSONObject("user_info")
                if (userInfo?.optInt("auth", 1) == 0) error("Xtream kullanıcı adı veya parola doğrulanamadı.")
                error(errorObject.optString("message").ifBlank { "Xtream API beklenmeyen bir yanıt verdi." })
            }
            return JSONArray(trimmed)
        }

        val categories = runCatching { request("get_live_categories") }.getOrDefault(JSONArray())
        val categoryNames = buildMap<String, String> {
            for (i in 0 until categories.length()) {
                val item = categories.optJSONObject(i) ?: continue
                val id = item.optString("category_id")
                val name = item.optString("category_name")
                if (id.isNotBlank() && name.isNotBlank()) put(id, name)
            }
        }
        val streams = request("get_live_streams")
        require(streams.length() > 0) { "Bu Xtream hesabında canlı TV kanalı bulunamadı." }
        require(streams.length() <= 10000) { "Sunucu 10.000'den fazla kanal döndürdü; liste sınırlandı." }

        val result = linkedMapOf<String, TvChannel>()
        for (i in 0 until streams.length()) {
            val item = streams.optJSONObject(i) ?: continue
            val id = item.optString("stream_id").trim()
            val name = item.optString("name").trim()
            if (id.isBlank() || name.isBlank() || !id.matches(Regex("[A-Za-z0-9_-]+"))) continue
            val extension = item.optString("container_extension").lowercase()
                .takeIf { it.matches(Regex("[a-z0-9]{2,5}")) } ?: "m3u8"
            val url = "$base/live/$user/$pass/$id.$extension"
            val categoryId = item.optString("category_id")
            val category = categoryNames[categoryId] ?: "Xtream"
            val logo = item.optString("stream_icon").takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            val tvgId = item.optString("epg_channel_id").ifBlank { item.optString("tvg_id") }
            if (!result.containsKey(url)) result[url] = TvChannel(result.size + 1, name, category, url, logo, "", "", tvgId)
        }
        require(result.isNotEmpty()) { "Xtream sunucusundan kullanılabilir yayın adresi alınamadı." }
        return result.values.mapIndexed { index, channel -> channel.copy(number = index + 1) }
    }
}

@Composable
internal fun XtreamImportScreen(
    isLoading: Boolean,
    status: String,
    onImport: (String, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var server by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().background(Color(0xFF080D18)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
            Text("XTREAM CODES", color = Color.White, style = MaterialTheme.typography.titleLarge)
        }
        Text("Sunucu bilgileri", color = Color(0xFFFF8A24), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = server, onValueChange = { server = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Sunucu adresi") }, placeholder = { Text("https://sunucu-adresi:port") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )
        OutlinedTextField(
            value = username, onValueChange = { username = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Kullanıcı adı") }
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Parola") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Text("Sunucu bilgileri ayrı ayar olarak saklanmaz. Ancak Xtream yayın URL'leri kullanıcı/parolayı içerebilir; kanal listesi ve yedekleri bu nedenle hassas kabul edin. Yalnızca erişim izniniz olan hizmetleri ekleyin.", color = Color(0xFF9AA8BC), fontSize = 11.sp)
        if (status.isNotBlank()) Text(status, color = Color(0xFF9AA8BC), fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { onImport(server.trim(), username.trim(), password) },
            enabled = !isLoading && server.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Text("Canlı kanalları getir")
        }
    }
}
