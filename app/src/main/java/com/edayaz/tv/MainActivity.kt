@file:androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])

package com.edayaz.tv

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.content.Context
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkInfo
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.math.hypot
import kotlin.math.abs
import kotlin.math.max

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF111B2D)
private val Orange = Color(0xFFFF8A24)
private val Muted = Color(0xFF9AA8BC)
private const val TV_SCHEDULE_URL = "https://canlitv.com/yayin-akisi/"

internal data class TvChannel(val number: Int, val name: String, val category: String, val url: String, val logo: String? = null, val tags: String = "", val country: String = "", val tvgId: String = "")
private data class YoutubeChannel(val name: String, val category: String, val handle: String)

private val youtubeChannels = listOf(
    YoutubeChannel("TRT Haber", "Haber", "@trthaber"),
    YoutubeChannel("CNN TÜRK", "Haber", "@cnnturk"),
    YoutubeChannel("NTV", "Haber", "@ntv"),
    YoutubeChannel("Habertürk", "Haber", "@HaberturkTV"),
    YoutubeChannel("TRT World", "Dünya", "@trtworld"),
    YoutubeChannel("Al Jazeera English", "Dünya", "@aljazeeraenglish"),
    YoutubeChannel("DW News", "Dünya", "@dwnews"),
    YoutubeChannel("FRANCE 24 English", "Dünya", "@FRANCE24")
)

private fun parseM3u(text: String): List<TvChannel> {
    require(text.length <= 12_000_000) { "Playlist dosyası çok büyük." }
    val result = mutableListOf<TvChannel>()
    var name = ""
    var group = "GENEL"
    var logo: String? = null
    var country = ""
    var tvgId = ""
    text.lineSequence().take(300_000).forEach { raw ->
        val line = raw.trim().removePrefix("\uFEFF")
        when {
            line.startsWith("#EXTINF", true) -> {
                val attrs = Regex("""([\w-]+)="([^"]*)"""").findAll(line)
                    .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                name = attrs["tvg-name"]?.takeIf { it.isNotBlank() }
                    ?: line.substringAfterLast(',').trim().ifBlank { "Kanal ${result.size + 1}" }
                group = attrs["group-title"]?.ifBlank { "GENEL" } ?: "GENEL"
                logo = attrs["tvg-logo"]?.takeIf { it.startsWith("http", true) }
                country = attrs["tvg-country"]?.trim().orEmpty()
                tvgId = attrs["tvg-id"]?.trim().orEmpty()
            }
            line.startsWith("#EXTGRP:", true) -> group = line.substringAfter(':').trim().ifBlank { "GENEL" }
            line.isBlank() || line.startsWith("#") -> Unit
            line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                val safeUrl = runCatching { URI(line).takeIf { it.scheme in listOf("http", "https") && it.host != null }?.toASCIIString() }.getOrNull()
                if (safeUrl != null && safeUrl.length <= 8192) {
                    result += TvChannel(result.size + 1, name.ifBlank { "Kanal ${result.size + 1}" }, group, safeUrl, logo, "", country, tvgId)
                }
                name = ""; group = "GENEL"; logo = null; country = ""; tvgId = ""
            }
        }
    }
    val uniqueByUrl = linkedMapOf<String, TvChannel>()
    val qualitySuffix = Regex("""\s*\((?:\d{3,4}p|SD|HD|FHD|UHD|4K)[^)]*\)\s*$""", RegexOption.IGNORE_CASE)
    result.forEach { candidate ->
        val previous = uniqueByUrl[candidate.url]
        if (previous == null) {
            uniqueByUrl[candidate.url] = candidate
        } else {
            val previousNameIsQualityTagged = qualitySuffix.containsMatchIn(previous.name)
            val candidateNameIsQualityTagged = qualitySuffix.containsMatchIn(candidate.name)
            uniqueByUrl[candidate.url] = previous.copy(
                name = if (previousNameIsQualityTagged && !candidateNameIsQualityTagged) candidate.name else previous.name,
                category = if (previous.category.equals("GENEL", true) && !candidate.category.equals("GENEL", true)) candidate.category else previous.category,
                logo = previous.logo ?: candidate.logo,
                country = previous.country.ifBlank { candidate.country },
                tags = previous.tags.ifBlank { candidate.tags }
            )
        }
    }
    return uniqueByUrl.values.mapIndexed { index, channel -> channel.copy(number = index + 1) }
}

private fun serializeM3u(channels: List<TvChannel>): String = buildString {
    append("#EXTM3U\n")
    channels.forEach { channel ->
        append("#EXTINF:-1")
        if (channel.tvgId.isNotBlank()) append(" tvg-id=").append('"').append(channel.tvgId).append('"')
        if (!channel.logo.isNullOrBlank()) append(" tvg-logo=").append('"').append(channel.logo).append('"')
        if (channel.country.isNotBlank()) append(" tvg-country=").append('"').append(channel.country).append('"')
        append(" group-title=").append('"').append(channel.category).append('"')
            .append(',').append(channel.name).append('\n')
        append(channel.url).append('\n')
    }
}

private fun hasValidatedInternet(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private fun diagnosePlaybackConnection(context: Context): String {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val network = manager.activeNetwork
    val caps = network?.let(manager::getNetworkCapabilities)
    if (caps == null) {
        @Suppress("DEPRECATION")
        val wifiEnabled = runCatching { (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).isWifiEnabled }.getOrDefault(false)
        return if (!wifiEnabled) "Wi-Fi kapalı ve etkin bir mobil bağlantı bulunamadı." else "Wi-Fi açık ancak ağa bağlı değil; internet bağlantısı yok."
    }
    if (!caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
        !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return "Ağa bağlısınız ancak internet erişimi yok."
    return "İnternet bağlantısı var ancak yayın sunucusu veya kanal akışı yanıt vermiyor."
}

private fun categoryName(raw: String): String {
    val s = raw.lowercase()
    return when {
        listOf("haber", "news", "cnn", "ntv").any(s::contains) -> "Haber"
        listOf("belgesel", "documentary", "history", "nat geo", "discovery").any(s::contains) -> "Belgesel"
        listOf("spor", "sport", "football", "futbol").any(s::contains) -> "Spor"
        listOf("film", "sinema", "movie", "cinema").any(s::contains) -> "Sinema"
        listOf("music", "müzik", "radyo").any(s::contains) -> "Müzik"
        listOf("çocuk", "cocuk", "kids", "cartoon").any(s::contains) -> "Çocuk"
        listOf("science", "bilim", "space", "uzay").any(s::contains) -> "Bilim & Uzay"
        listOf("nature", "doğa", "doga", "animal").any(s::contains) -> "Doğa"
        listOf("world", "dünya", "dunya", "international").any(s::contains) -> "Dünya"
        else -> "Diğer"
    }
}


private fun fetchRadioBrowserStations(countryCode: String = "TR", countryName: String = "Türkiye"): List<TvChannel> {
    val code = countryCode.uppercase(java.util.Locale.ROOT)
    require(code.matches(Regex("[A-Z]{2}"))) { "Geçersiz ülke kodu" }
    val endpoints = listOf(
        "https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/$code?hidebroken=true&limit=1000&order=clickcount&reverse=true",
        "https://all.api.radio-browser.info/json/stations/search?countrycode=$code&hidebroken=true&limit=1000&order=clickcount&reverse=true"
    )
    val stations = linkedMapOf<String, TvChannel>()
    for (endpoint in endpoints) {
        if (stations.isNotEmpty()) break
        runCatching {
            val connection = (URL(endpoint).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 12000; readTimeout = 18000
                setRequestProperty("User-Agent", "EDAYAZ-TV/1.4 (Android radio directory)")
                setRequestProperty("Accept", "application/json")
            }
            val payload = try { connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } } finally { connection.disconnect() }
            val array = org.json.JSONArray(payload)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                val stream = item.optString("url_resolved").ifBlank { item.optString("url") }.trim()
                val returnedCode = item.optString("countrycode").uppercase()
                val country = item.optString("country").ifBlank { countryName }
                val codec = item.optString("codec").lowercase()
                val tags = item.optString("tags")
                val forbidden = Regex("\\b(tv|television|iptv|video)\\b", RegexOption.IGNORE_CASE)
                if (name.isBlank() || stream.isBlank() || !(stream.startsWith("http://", true) || stream.startsWith("https://", true)) || (returnedCode.isNotBlank() && returnedCode != code) || forbidden.containsMatchIn(name) || forbidden.containsMatchIn(tags) || !item.optBoolean("lastcheckok", true)) continue
                if (codec.isNotBlank() && codec !in setOf("mp3", "aac", "ogg", "opus", "flac", "mpeg")) continue
                val logo = item.optString("favicon").takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                val id = item.optString("stationuuid").ifBlank { stream.substringBefore("?") }
                if (!stations.containsKey(id)) stations[id] = TvChannel(stations.size + 1, name, country, stream, logo, tags, country)
            }
        }
    }
    return stations.values.toList().mapIndexed { index, station -> station.copy(number = index + 1) }
}
private data class TvLogoRecord(val id: String, val url: String)

private fun normalizeTvLogoKey(value: String): String {
    val cleaned = value
        .replace(Regex("\\[[^\\]]*]"), " ")
        .replace(Regex("\\((?=[^)]*(?:\\b\\d{3,4}p\\b|turkiye|turkey|geo-blocked|not 24/7))[^)]*\\)", RegexOption.IGNORE_CASE), " ")
    val normalized = java.text.Normalizer.normalize(cleaned, java.text.Normalizer.Form.NFD)
    return normalized.replace(Regex("\\p{M}+"), "")
        .lowercase(java.util.Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "")
}

private fun fetchVerifiedTvLogoMap(context: Context): Map<String, TvLogoRecord> = runCatching {
    val payload = context.assets.open("tv-logo-map-tr.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    val root = org.json.JSONObject(payload)
    val array = root.optJSONArray("channels") ?: return@runCatching emptyMap()
    buildMap {
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("id").trim()
            val name = item.optString("name").trim()
            val url = item.optString("logo").trim()
            if (id.isBlank() || name.isBlank() || !url.startsWith("https://", true)) continue
            val record = TvLogoRecord(id, url)
            if (!containsKey("id:$id")) put("id:$id", record)
            normalizeTvLogoKey(name).takeIf { it.isNotBlank() }?.let { key ->
                if (!containsKey("name:$key")) put("name:$key", record)
            }
            item.optString("alt_names").split(';').map(::normalizeTvLogoKey)
                .filter(String::isNotBlank).forEach { key ->
                    if (!containsKey("name:$key")) put("name:$key", record)
                }
        }
    }
}.getOrDefault(emptyMap())

@Composable
private fun RadioVisualizer(spectrum: List<Float>, style: Int) {
    val values = if (spectrum.isEmpty()) List(40) { 0.08f } else spectrum
    Canvas(Modifier.fillMaxWidth().height(104.dp)) {
        val count = values.size.coerceAtMost(64)
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val maxValue = size.height * 0.43f
        when (style) {
            0 -> {
                val gap = 3.dp.toPx()
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                values.take(count).forEachIndexed { index, raw ->
                    val h = (raw.coerceIn(0.035f, 1f) * maxValue * 2f).coerceAtLeast(4.dp.toPx())
                    val x = index * (barWidth + gap)
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFF20E4CE), Color(0xFF398BFF), Color(0xFFFF8A24))),
                        topLeft = Offset(x, centerY - h / 2f),
                        size = androidx.compose.ui.geometry.Size(barWidth, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
                    )
                }
            }
            1 -> {
                val path = Path()
                values.take(count).forEachIndexed { index, raw ->
                    val x = size.width * index / (count - 1).coerceAtLeast(1)
                    val y = centerY - raw.coerceIn(0.02f, 1f) * maxValue
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Color(0xFF24DCC8), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                val lower = Path()
                values.take(count).forEachIndexed { index, raw ->
                    val x = size.width * index / (count - 1).coerceAtLeast(1)
                    val y = centerY + raw.coerceIn(0.02f, 1f) * maxValue
                    if (index == 0) lower.moveTo(x, y) else lower.lineTo(x, y)
                }
                drawPath(lower, Color(0xFF6D8FFF), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
            2 -> {
                drawCircle(Color(0xFF24364F), radius = 27.dp.toPx(), center = Offset(centerX, centerY), style = Stroke(width = 1.dp.toPx()))
                drawCircle(Color(0xFF24DCC8), radius = 18.dp.toPx(), center = Offset(centerX, centerY), style = Stroke(width = 2.dp.toPx()))
                values.take(count).forEachIndexed { index, raw ->
                    val angle = (Math.PI * 2.0 * index / count - Math.PI / 2.0).toFloat()
                    val inner = 34.dp.toPx()
                    val outer = inner + raw.coerceIn(0.04f, 1f) * 28.dp.toPx()
                    val start = Offset(centerX + kotlin.math.cos(angle) * inner, centerY + kotlin.math.sin(angle) * inner)
                    val end = Offset(centerX + kotlin.math.cos(angle) * outer, centerY + kotlin.math.sin(angle) * outer)
                    drawLine(if (index % 3 == 0) Color(0xFFFF8A24) else Color(0xFF24DCC8), start, end, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            4 -> {
                // Mirrored spectrum: paired bars grow from a central baseline.
                val gap = 2.dp.toPx()
                val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.5f)
                values.take(count).forEachIndexed { index, raw ->
                    val h = (raw.coerceIn(0.035f, 1f) * size.height * 0.42f).coerceAtLeast(3.dp.toPx())
                    val x = index * (barWidth + gap)
                    val color = when (index % 3) {
                        0 -> Color(0xFF24DCC8)
                        1 -> Color(0xFF6D8FFF)
                        else -> Color(0xFFFF8A24)
                    }
                    drawRoundRect(color.copy(alpha = 0.92f), Offset(x, centerY - h), androidx.compose.ui.geometry.Size(barWidth, h), androidx.compose.ui.geometry.CornerRadius(barWidth / 2f))
                    drawRoundRect(color.copy(alpha = 0.48f), Offset(x, centerY + 2.dp.toPx()), androidx.compose.ui.geometry.Size(barWidth, h * 0.72f), androidx.compose.ui.geometry.CornerRadius(barWidth / 2f))
                }
                drawLine(Color(0xFF52647D), Offset(0f, centerY), Offset(size.width, centerY), 1.dp.toPx())
            }
            5 -> {
                // Circular waveform: a continuous audio-driven ring with a soft halo.
                val radius = minOf(size.width, size.height) * 0.29f
                val path = Path()
                values.take(count).forEachIndexed { index, raw ->
                    val angle = (Math.PI * 2.0 * index / count - Math.PI / 2.0).toFloat()
                    val r = radius + raw.coerceIn(0.035f, 1f) * 24.dp.toPx()
                    val point = Offset(centerX + kotlin.math.cos(angle) * r, centerY + kotlin.math.sin(angle) * r)
                    if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                }
                path.close()
                drawCircle(Color(0xFF24DCC8).copy(alpha = 0.12f), radius + 28.dp.toPx(), Offset(centerX, centerY))
                drawPath(path, Color(0xFF24DCC8).copy(alpha = 0.18f), style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round))
                drawPath(path, brush = Brush.sweepGradient(listOf(Color(0xFF24DCC8), Color(0xFF6D8FFF), Color(0xFFFF8A24), Color(0xFF24DCC8)), Offset(centerX, centerY)), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(Color(0xFF0D1728), radius * 0.62f, Offset(centerX, centerY))
                drawCircle(Color(0xFF24DCC8).copy(alpha = 0.65f), radius * 0.62f, Offset(centerX, centerY), style = Stroke(width = 1.dp.toPx()))
            }
            else -> {
                // Particle field: each FFT bin drives a point's orbit radius and size.
                val maxRadius = minOf(size.width, size.height) * 0.43f
                values.take(count).forEachIndexed { index, raw ->
                    val level = raw.coerceIn(0.035f, 1f)
                    val angle = (Math.PI * 2.0 * index / count - Math.PI / 2.0).toFloat()
                    val radius = maxRadius * (0.28f + level * 0.68f)
                    val point = Offset(centerX + kotlin.math.cos(angle) * radius, centerY + kotlin.math.sin(angle) * radius)
                    val dotRadius = (1.8f + level * 3.2f).dp.toPx()
                    val color = when (index % 3) {
                        0 -> Color(0xFF24DCC8)
                        1 -> Color(0xFF6D8FFF)
                        else -> Color(0xFFFF8A24)
                    }
                    drawCircle(color.copy(alpha = 0.22f), dotRadius * 2.1f, point)
                    drawCircle(color, dotRadius, point)
                }
                drawCircle(Color(0xFF24DCC8).copy(alpha = 0.35f), maxRadius * 0.18f, Offset(centerX, centerY), style = Stroke(width = 1.dp.toPx()))
            }
        }
    }
}

class MainActivity : FragmentActivity() {
    private val crashFileName = "edayaz-last-crash.txt"

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashRecorder()
        val previousCrash = java.io.File(filesDir, crashFileName)
        if (previousCrash.exists()) {
            val report = runCatching { previousCrash.readText(Charsets.UTF_8) }.getOrDefault("Çökme kaydı okunamadı.")
            showCrashReport(report)
            return
        }
        launchMainUi()
    }

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val report = buildString {
                    appendLine("EDAYAZ TV - ÇÖKME RAPORU")
                    appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
                    appendLine("Cihaz: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                    appendLine("Uygulama: ${packageName}")
                    appendLine("İş parçacığı: ${thread.name}")
                    appendLine("Zaman: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
                    appendLine()
                    append(error.stackTraceToString())
                }
                java.io.File(filesDir, crashFileName).writeText(report, Charsets.UTF_8)
            }
            previous?.uncaughtException(thread, error)
                ?: run {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    kotlin.system.exitProcess(10)
                }
        }
    }

    private fun showCrashReport(report: String) {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(16))
            setBackgroundColor(android.graphics.Color.rgb(8, 13, 24))
        }
        val title = android.widget.TextView(this).apply {
            text = "EDAYAZ TV • HATA KAYDI"
            textSize = 20f
            setTextColor(android.graphics.Color.rgb(255, 138, 36))
        }
        val intro = android.widget.TextView(this).apply {
            text = "Uygulama önceki açılışta beklenmedik şekilde kapandı. Aşağıdaki rapor hatanın nedenini bulmamı sağlayacak."
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(0, dp(12), 0, dp(12))
        }
        val details = android.widget.TextView(this).apply {
            text = report
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(android.graphics.Color.rgb(220, 228, 240))
            setTextIsSelectable(true)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val scroll = android.widget.ScrollView(this).apply {
            addView(details)
            layoutParams = android.widget.LinearLayout.LayoutParams(-1, 0, 1f)
            setBackgroundColor(android.graphics.Color.rgb(17, 27, 45))
        }
        val copy = android.widget.Button(this).apply {
            text = "HATA RAPORUNU KOPYALA"
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("EDAYAZ TV crash report", report))
                text = "RAPOR KOPYALANDI"
            }
        }
        val retry = android.widget.Button(this).apply {
            text = "NORMAL AÇILIŞI TEKRAR DENE"
            setOnClickListener {
                runCatching { java.io.File(filesDir, crashFileName).delete() }
                launchMainUi()
            }
        }
        root.addView(title)
        root.addView(intro)
        root.addView(scroll)
        root.addView(copy)
        root.addView(retry)
        setContentView(root)
    }

    @Suppress("DEPRECATION")
    private fun launchMainUi() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        setContent { EdayazTvApp() }
    }
}

@UnstableApi
@Composable
private fun EdayazTvApp() {
    val context = LocalContext.current
    val player = remember(context) { ExoPlayer.Builder(context.applicationContext).build() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        var resumeAfterForeground = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    resumeAfterForeground = player.isPlaying
                    player.pause()
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeAfterForeground) { player.play(); resumeAfterForeground = false }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var epgPrograms by remember { mutableStateOf<List<XmlTvProgramme>>(emptyList()) }
    var epgStatus by remember { mutableStateOf("EPG dosyası yüklenmedi") }
    var selected by remember { mutableIntStateOf(-1) }
    var streamUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Kanallar hazırlanıyor…") }
    var isPlaying by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("EDAYAZ Birleşik Liste") }
    var fullScreen by remember { mutableStateOf(false) }
    var drawerOpen by remember { mutableStateOf(false) }
    var overlayList by remember { mutableStateOf(false) }
    var multiView by remember { mutableStateOf(false) }
    var categoryPicker by remember { mutableStateOf(false) }
    var activeCategory by remember { mutableStateOf("") }
    var groupPage by remember { mutableIntStateOf(0) }
    var youtubeMode by remember { mutableStateOf(false) }
    var radioMode by remember { mutableStateOf(false) }
    var xtreamMode by remember { mutableStateOf(false) }
    var xtreamLoading by remember { mutableStateOf(false) }
    var xtreamStatus by remember { mutableStateOf("Xtream Codes sunucu bilgilerini girin.") }
    var countryMode by remember { mutableStateOf(false) }
    var countryChannelsMode by remember { mutableStateOf(false) }
    var currentCountryName by remember { mutableStateOf("") }
    var countryChannels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var pendingCountryChannels by remember { mutableStateOf<List<TvChannel>?>(null) }
    var pendingCountryName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var youtubeQuery by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getStringSet("tv_favorites", emptySet())?.toSet() ?: emptySet()) }
    var voiceQuery by remember { mutableStateOf("") }
    var verticalOverlay by remember { mutableStateOf(false) }
    var editChannel by remember { mutableStateOf<TvChannel?>(null) }
    var editOrder by remember { mutableStateOf("") }
    var editVoiceStep by remember { mutableIntStateOf(0) }
    var showGestureGuide by remember { mutableStateOf(!context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getBoolean("gesture_guide_seen_v2", false)) }
    var playbackControlsVisible by remember { mutableStateOf(false) }
    var youtubeLastUrl by remember { mutableStateOf("https://youtube.com/playlist?list=PLDqeHyMqCZ2xUIg82higJdctXBHjB6baQ") }
    var showPlaylistManager by remember { mutableStateOf(false) }
    var parentalControlMode by remember { mutableStateOf(false) }
    var lockedChannelUrls by remember { mutableStateOf(TvProtectionStore.lockedUrls(context)) }
    var worldPoolMode by remember { mutableStateOf(false) }
    var worldChannels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var worldCategory by remember { mutableStateOf("Tümü") }
    var worldSearch by remember { mutableStateOf("") }
    var worldLoading by remember { mutableStateOf(false) }
    var batchCheckMode by remember { mutableStateOf(false) }
    var batchProfile by remember { mutableIntStateOf(1) }
    var batchWorkId by remember { mutableStateOf<String?>(null) }
    var batchProgressText by remember { mutableStateOf("Henüz kontrol başlatılmadı.") }
    var batchDone by remember { mutableIntStateOf(0) }
    var batchTotal by remember { mutableIntStateOf(0) }
    var batchFailed by remember { mutableIntStateOf(0) }
    var batchCsvPath by remember { mutableStateOf<String?>(null) }
    var batchXlsxPath by remember { mutableStateOf<String?>(null) }
    var tvSettingsMode by remember { mutableStateOf(false) }
    var tvScaleMode by remember { mutableIntStateOf(context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getInt("tv_scale_mode", 0).coerceIn(0, 5)) }
    var qrTransferMode by remember { mutableStateOf(false) }
    var favoritesMode by remember { mutableStateOf(false) }
    var nonworkingMode by remember { mutableStateOf(false) }
    var nonworkingChannelUrls by remember { mutableStateOf(context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getStringSet("nonworking_channel_urls", emptySet())?.toSet() ?: emptySet()) }
    var lastCheckedUrls by remember { mutableStateOf(context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getStringSet("last_check_checked_urls", emptySet())?.toSet() ?: emptySet()) }
    var lastFailedUrls by remember { mutableStateOf(context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getStringSet("last_check_failed_urls", emptySet())?.toSet() ?: emptySet()) }
    var screenLocked by remember { mutableStateOf(false) }
    var castActive by remember { mutableStateOf(TvCastSupport.isConnected(context)) }
    var validatedNetwork by remember { mutableStateOf(hasValidatedInternet(context)) }
    LaunchedEffect(Unit) { while (true) { castActive = TvCastSupport.isConnected(context); delay(1000) } }
    LaunchedEffect(streamUrl) {
        while (true) {
            val nowValid = hasValidatedInternet(context)
            if (nowValid && !validatedNetwork && streamUrl.isNotBlank() && !castActive) {
                runCatching { player.setMediaItem(MediaItem.fromUri(streamUrl)); player.prepare(); player.playWhenReady = true }
                status = "İnternet geri geldi; son kanal yeniden bağlanıyor…"
            }
            validatedNetwork = nowValid
            delay(1800)
        }
    }
    var profileNameInput by remember { mutableStateOf("") }
    var savedProfileNames by remember { mutableStateOf(emptyList<String>()) }

    fun enqueueBatchCheck() {
        runCatching {
            val file = java.io.File(context.filesDir, "tv-batch-check.m3u")
            file.writeText(serializeM3u(channels), Charsets.UTF_8)
            val request = TvChannelCheckWorker.request(file, batchProfile)
            WorkManager.getInstance(context).enqueueUniqueWork("edayaz-tv-channel-check", ExistingWorkPolicy.KEEP, request)
            batchWorkId = request.id.toString(); batchDone = 0; batchFailed = 0; batchTotal = channels.size
            batchProgressText = "Kontrol kuyruğa alındı. Yalnız doğrulanmış Wi-Fi bağlantısı kullanılır."
        }.onFailure { batchProgressText = "Başlatılamadı: ${it.localizedMessage}" }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) status = "Bildirim izni verilmedi; kontrol çalışır ancak tamamlanma bildirimi görünmeyebilir."
        enqueueBatchCheck()
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                when (editVoiceStep) {
                    1 -> {
                        editChannel = channels.firstOrNull { it.name.contains(spoken.trim(), ignoreCase = true) } ?: editChannel
                        editVoiceStep = 2
                        status = "Şimdi yerleşeceği sıra numarasını söyleyin"
                    }
                    2 -> {
                        editOrder = Regex("\\d+").find(spoken)?.value ?: editOrder
                        editVoiceStep = 0
                    }
                    else -> {
                        if (worldPoolMode) worldSearch = spoken.trim() else voiceQuery = spoken.trim()
                        overlayList = fullScreen; status = "Sesli arama: " + spoken.trim()
                    }
                }
            }
        }
    }
    val audioPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Kanal adını söyleyin")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            }
            runCatching { speechLauncher.launch(intent) }.onFailure { status = "Sesli arama başlatılamadı" }
        } else status = "Sesli arama için mikrofon izni gerekli"
    }
    fun startVoiceSearch() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Kanal adını söyleyin")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            }
            runCatching { speechLauncher.launch(intent) }.onFailure { status = "Sesli arama başlatılamadı" }
        } else audioPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(favorites) {
        context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit()
            .putStringSet("tv_favorites", favorites.toSet()).apply()
    }
    LaunchedEffect(tvScaleMode) {
        context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit().putInt("tv_scale_mode", tvScaleMode).apply()
    }

    LaunchedEffect(Unit) {
        val saved = java.io.File(context.filesDir, "kanallar.m3u")
        val original = java.io.File(context.filesDir, "kanallar-orijinal.m3u")
        val bundled = runCatching {
            val rawAsset = context.assets.open("edayaz-birlesik.m3u.gz.b64").bufferedReader(Charsets.UTF_8).use { it.readText() }
            // Asset header and payload may be separated by a literal backslash-n, not a real newline.
            val payload = rawAsset.substringAfter("\\n", "").ifBlank { rawAsset.substringAfter('\n', "") }
            val encoded = payload.filterNot { it.isWhitespace() }
            require(encoded.startsWith("H4sIA")) { "Dahili kanal dosyasının kodlaması geçersiz." }
            val compressed = Base64.decode(encoded, Base64.DEFAULT)
            java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(compressed)).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
        val savedText = if (saved.exists()) runCatching { saved.readText(Charsets.UTF_8) }.getOrNull() else null
        val savedList = savedText?.let { runCatching { parseM3u(it) }.getOrNull() }.orEmpty()
        val bundledList = bundled?.let { runCatching { parseM3u(it) }.getOrNull() }.orEmpty()
        val chosenText = if (savedList.isNotEmpty()) savedText else bundled
        val chosenList = if (savedList.isNotEmpty()) savedList else bundledList
        if (chosenList.isNotEmpty() && chosenText != null) {
            channels = chosenList.mapIndexed { index, channel -> channel.copy(number = index + 1) }
            // Fill only missing logos from the bundled Turkish channel catalogue.
            // Prefer an exact source channel ID; fall back to a conservative normalized channel-name match.
            val verifiedLogos = withContext(Dispatchers.IO) { fetchVerifiedTvLogoMap(context) }
            if (verifiedLogos.isNotEmpty()) {
                val completed = channels.map { channel ->
                    if (!channel.logo.isNullOrBlank()) channel
                    else {
                        val record = verifiedLogos["id:${channel.tvgId}"]
                            ?: verifiedLogos["name:${normalizeTvLogoKey(channel.name)}"]
                        if (record == null) channel
                        else channel.copy(logo = record.url, tvgId = channel.tvgId.ifBlank { record.id })
                    }
                }
                if (completed != channels) {
                    channels = completed
                    runCatching { saved.writeText(serializeM3u(completed), Charsets.UTF_8) }
                }
            }
            val rememberedUrl = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getString("tv_last_channel_url", null)
            selected = channels.indexOfFirst { it.url == rememberedUrl }.takeIf { it >= 0 } ?: 0
            streamUrl = channels[selected].url
            playlistName = if (savedList.isNotEmpty()) "kanallar.m3u" else "EDAYAZ Birleşik Liste"
            if (!saved.exists() || savedList.isEmpty()) runCatching { saved.writeText(chosenText, Charsets.UTF_8) }
            if (!original.exists()) runCatching { original.writeText(chosenText, Charsets.UTF_8) }
            runCatching {
                player.setMediaItem(MediaItem.fromUri(channels[selected].url))
                player.prepare()
                player.playWhenReady = true
                status = "${channels[selected].name} yükleniyor…"
            }.onFailure { status = "Son kanal açılamadı: ${it.localizedMessage ?: "yayın hatası"}" }
        } else {
            channels = emptyList()
            selected = -1
            status = "Dahili kanal listesi okunamadı. Menüden kanallar.m3u yükleyin."
        }
    }

    LaunchedEffect(Unit) {
        val worldCache = java.io.File(context.filesDir, "world-pool.m3u")
        val countryCache = java.io.File(context.filesDir, "world-country.m3u")
        if (worldChannels.isEmpty() && worldCache.exists()) {
            worldChannels = runCatching { parseM3u(worldCache.readText(Charsets.UTF_8)).mapIndexed { i, ch -> ch.copy(number = i + 1) } }.getOrDefault(emptyList())
        }
        if (countryChannels.isEmpty() && countryCache.exists()) {
            countryChannels = runCatching { parseM3u(countryCache.readText(Charsets.UTF_8)).mapIndexed { i, ch -> ch.copy(number = i + 1) } }.getOrDefault(emptyList())
        }
    }

    fun playChannel(channel: TvChannel) {
        selected = channels.indexOfFirst { it.url == channel.url }
        streamUrl = channel.url
        context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit()
            .putString("tv_last_channel_url", channel.url).putString("tv_last_channel_name", channel.name).apply()
        if (castActive && TvCastSupport.play(context, channel.url, channel.name)) {
            player.pause()
            status = "${channel.name} Chromecast'e gönderildi • Telefon kumanda olarak kullanılabilir"
        } else runCatching {
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
            status = "${channel.name} yükleniyor…"
        }.onFailure { status = "Yayın başlatılamadı: ${it.localizedMessage ?: "adres hatası"}" }
    }
    fun playRadioStation(station: TvChannel) {
        streamUrl = station.url
        context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit()
            .putString("radio_last_station_url", station.url)
            .putString("radio_last_station_name", station.name).apply()
        if (castActive && TvCastSupport.play(context, station.url, station.name)) {
            player.pause()
            status = "${station.name} Chromecast'e gönderildi • Telefon kumanda olarak kullanılabilir"
        } else runCatching {
            player.setMediaItem(MediaItem.fromUri(station.url))
            player.prepare()
            player.playWhenReady = true
            status = "${station.name} yükleniyor…"
        }.onFailure { status = "Radyo başlatılamadı: ${it.localizedMessage ?: "adres hatası"}" }
    }

    fun playUrl() {
        val u = streamUrl.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) { status = "Geçerli bir http/https yayın adresi girin"; return }
        runCatching { player.setMediaItem(MediaItem.fromUri(u)); player.prepare(); player.playWhenReady = true; status = "Yayın yükleniyor…" }
            .onFailure { status = "Yayın başlatılamadı: ${it.localizedMessage ?: "adres hatası"}" }
    }

    fun openTvSchedule() {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TV_SCHEDULE_URL)))
        }.onFailure {
            status = "Yayın akışı açılamadı: ${it.localizedMessage ?: "tarayıcı bulunamadı"}"
        }
    }

    val epgPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)?.use { XmlTvParser.parse(it) }
                ?: error("EPG dosyası okunamadı")
        }.onSuccess { parsed ->
            epgPrograms = parsed
            epgStatus = "${parsed.size} EPG programı yüklendi"
        }.onFailure { epgStatus = "EPG okunamadı: ${it.localizedMessage ?: "dosya hatası"}" }
    }
    val activeEpgProgramme = epgPrograms.firstOrNull { programme ->
        programme.channelId == channels.getOrNull(selected)?.tvgId &&
            programme.startMillis <= System.currentTimeMillis() && programme.stopMillis > System.currentTimeMillis()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Dosya okunamadı")
            }.onSuccess { text ->
                runCatching { parseM3u(text) }.onSuccess { imported ->
                    if (imported.isEmpty()) status = "Listede geçerli kanal bulunamadı"
                    else {
                        val original = java.io.File(context.filesDir, "kanallar-orijinal.m3u")
                        if (!original.exists()) runCatching { original.writeText(text, Charsets.UTF_8) }
                        val existingUrls = channels.map { it.url }.toHashSet()
                        val additions = imported.filter { existingUrls.add(it.url) }
                        channels = (channels + additions).mapIndexed { index, ch -> ch.copy(number = index + 1) }
                        if (selected < 0 && channels.isNotEmpty()) selected = 0
                        playlistName = "kanallar.m3u"
                        runCatching { java.io.File(context.filesDir, "kanallar.m3u").writeText(serializeM3u(channels), Charsets.UTF_8) }
                        status = "${additions.size} yeni kanal eklendi • ${imported.size - additions.size} aynı URL atlandı • mevcut liste korundu"
                    }
                }.onFailure { status = "Playlist hatası: ${it.localizedMessage}" }
            }.onFailure { status = "Dosya okunamadı: ${it.localizedMessage}" }
        }
    }

    fun mergeBackupPreferences(payload: TvBackupPayload) {
        val prefs = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE)
        val edit = prefs.edit()
        payload.preferences.forEach { (key, value) ->
            if (!prefs.contains(key)) when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Long -> edit.putLong(key, value)
                is Double -> edit.putFloat(key, value.toFloat())
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        edit.apply()
        if (payload.profiles.isNotEmpty()) {
            val dir = java.io.File(context.filesDir, "playlist_profiles").apply { mkdirs() }
            payload.profiles.forEach { (name, contents) ->
                if (name.matches(Regex("[A-Za-z0-9 _-]{1,60}\\.m3u"))) {
                    val target = java.io.File(dir, name)
                    if (!target.exists()) runCatching { target.writeText(contents, Charsets.UTF_8) }
                }
            }
        }
    }

    fun saveChannels() {
        runCatching { java.io.File(context.filesDir, "kanallar.m3u").writeText(serializeM3u(channels), Charsets.UTF_8) }
            .onSuccess { status = "Kanal sıralaması kaydedildi" }
            .onFailure { status = "Kaydetme başarısız: " + (it.localizedMessage ?: "dosya hatası") }
    }
    fun refreshPlaylistProfiles() {
        val dir = java.io.File(context.filesDir, "playlist_profiles")
        savedProfileNames = dir.listFiles()?.filter { it.isFile && it.extension.equals("m3u", true) }?.map { it.nameWithoutExtension }?.sorted() ?: emptyList()
    }
    fun savePersonalPlaylist() {
        val clean = profileNameInput.trim().replace(Regex("[^A-Za-z0-9 _-]"), "").replace(Regex("\\s+"), " ")
        if (clean.isBlank()) { status = "Kişisel liste için bir ad girin"; return }
        runCatching {
            val dir = java.io.File(context.filesDir, "playlist_profiles").apply { mkdirs() }
            val safe = clean.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48).ifBlank { "Kisisel_Liste" }
            java.io.File(dir, safe + ".m3u").writeText(serializeM3u(channels), Charsets.UTF_8)
            refreshPlaylistProfiles(); profileNameInput = ""; status = "Kişisel liste kaydedildi: " + clean
        }.onFailure { status = "Kişisel liste kaydedilemedi: " + (it.localizedMessage ?: "dosya hatası") }
    }
    fun loadPersonalPlaylist(name: String) {
        val safe = name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)
        runCatching {
            val file = java.io.File(java.io.File(context.filesDir, "playlist_profiles"), safe + ".m3u")
            val loaded = parseM3u(file.readText(Charsets.UTF_8))
            require(loaded.isNotEmpty()) { "Listede kanal bulunamadı" }
            channels = loaded.mapIndexed { index, ch -> ch.copy(number = index + 1) }
            selected = 0; playlistName = name
            java.io.File(context.filesDir, "kanallar.m3u").writeText(serializeM3u(channels), Charsets.UTF_8)
            streamUrl = channels.first().url; status = name + " kişisel listesi açıldı"; showPlaylistManager = false
        }.onFailure { status = "Liste açılamadı: " + (it.localizedMessage ?: "dosya hatası") }
    }
    fun restoreOriginalPlaylist() {
        runCatching {
            val original = java.io.File(context.filesDir, "kanallar-orijinal.m3u")
            require(original.exists()) { "Henüz orijinal liste yedeği yok. Önce bir M3U listesi yükleyin." }
            val restored = parseM3u(original.readText(Charsets.UTF_8))
            require(restored.isNotEmpty()) { "Orijinal yedek boş veya geçersiz." }
            channels = restored.mapIndexed { index, ch -> ch.copy(number = index + 1) }
            selected = 0; playlistName = "Orijinal Kanal Listesi"
            java.io.File(context.filesDir, "kanallar.m3u").writeText(serializeM3u(channels), Charsets.UTF_8)
            streamUrl = channels.first().url; status = "Orijinal kanal listesine dönüldü"; showPlaylistManager = false
        }.onFailure { status = "Orijinal liste geri yüklenemedi: " + (it.localizedMessage ?: "dosya hatası") }
    }
    val batchCsvExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val path = batchCsvPath
        if (uri != null && path != null) runCatching { context.contentResolver.openOutputStream(uri)?.use { out -> java.io.File(path).inputStream().use { it.copyTo(out) } } ?: error("Dosya açılamadı") }
            .onSuccess { status = "CSV raporu kaydedildi" }.onFailure { status = "Rapor kaydedilemedi: ${it.localizedMessage}" }
    }
    val fullBackupExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runCatching {
            val bytes = TvBackupManager.create(context, serializeM3u(channels), favorites, lockedChannelUrls, serializeM3u(countryChannels), serializeM3u(worldChannels))
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Yedek dosyası oluşturulamadı")
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(Intent.createChooser(share, "EDAYAZ TV yedeğini paylaş")) }
        }.onSuccess { status = "Tam yedek oluşturuldu ve paylaşım menüsü açıldı." }
            .onFailure { status = "Tam yedek oluşturulamadı: ${it.localizedMessage}" }
    }
    val fullBackupImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val payload = context.contentResolver.openInputStream(uri)?.use { TvBackupManager.read(it) } ?: error("Yedek dosyası okunamadı")
            val imported = parseM3u(payload.playlist)
            require(imported.isNotEmpty()) { "Yedek kanal listesi boş." }
            val existingUrls = channels.map { it.url }.toHashSet()
            val additions = imported.filter { existingUrls.add(it.url) }
            channels = (channels + additions).mapIndexed { index, ch -> ch.copy(number = index + 1) }
            if (payload.countryPlaylist.isNotBlank()) {
                val countryImported = parseM3u(payload.countryPlaylist)
                val countryUrls = countryChannels.map { it.url }.toHashSet()
                countryChannels = (countryChannels + countryImported.filter { countryUrls.add(it.url) }).mapIndexed { index, ch -> ch.copy(number = index + 1) }
            }
            if (payload.worldPlaylist.isNotBlank()) {
                val worldImported = parseM3u(payload.worldPlaylist)
                val worldUrls = worldChannels.map { it.url }.toHashSet()
                worldChannels = (worldChannels + worldImported.filter { worldUrls.add(it.url) }).mapIndexed { index, ch -> ch.copy(number = index + 1) }
            }
            favorites = favorites + payload.favorites
            lockedChannelUrls = lockedChannelUrls + payload.lockedUrls
            TvProtectionStore.saveLockedUrls(context, lockedChannelUrls)
            mergeBackupPreferences(payload)
            java.io.File(context.filesDir, "kanallar.m3u").writeText(serializeM3u(channels), Charsets.UTF_8)
            if (countryChannels.isNotEmpty()) java.io.File(context.filesDir, "world-country.m3u").writeText(serializeM3u(countryChannels), Charsets.UTF_8)
            if (worldChannels.isNotEmpty()) java.io.File(context.filesDir, "world-pool.m3u").writeText(serializeM3u(worldChannels), Charsets.UTF_8)
            status = "Yedek eklendi: ${additions.size} yeni kanal, ${imported.size - additions.size} aynı URL atlandı."
        }.onFailure { status = "Yedek aktarılamadı: ${it.localizedMessage}" }
    }

    val batchXlsxExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        val path = batchXlsxPath
        if (uri != null && path != null) runCatching { context.contentResolver.openOutputStream(uri)?.use { out -> java.io.File(path).inputStream().use { it.copyTo(out) } } ?: error("Dosya açılamadı") }
            .onSuccess { status = "Excel raporu kaydedildi" }.onFailure { status = "Rapor kaydedilemedi: ${it.localizedMessage}" }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(serializeM3u(channels)) }
                ?: error("Dosya oluşturulamadı")
        }.onSuccess { status = "kanallar.m3u dışa aktarıldı" }
            .onFailure { status = "Dışa aktarma başarısız: " + (it.localizedMessage ?: "dosya hatası") }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) { isPlaying = value; if (value) status = "CANLI YAYIN" }
            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                status = "Yayın hatası (${error.errorCodeName}). ${diagnosePlaybackConnection(context)}"
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) status = "Yayın yükleniyor…"
                if (state == Player.STATE_ENDED) status = "Yayın sona erdi"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    val unlockedChannels = channels.filter { it.url !in lockedChannelUrls }
    val normalizedVoiceQuery = voiceQuery.lowercase(java.util.Locale("tr", "TR"))
    val categories = unlockedChannels.map { categoryName(it.category) }.distinct().sorted()
    val categoryChannels = if (activeCategory.isBlank()) unlockedChannels else unlockedChannels.filter { categoryName(it.category) == activeCategory }
    val visibleChannels = if (normalizedVoiceQuery.isBlank()) categoryChannels else categoryChannels.filter { it.name.lowercase(java.util.Locale("tr", "TR")).contains(normalizedVoiceQuery) || it.category.lowercase(java.util.Locale("tr", "TR")).contains(normalizedVoiceQuery) }
    val currentSet = if (activeCategory.isBlank()) unlockedChannels else categoryChannels
    val pageCount = (currentSet.size + 9) / 10
    val pageChannels = currentSet.drop(groupPage * 10).take(10)

    MaterialTheme(colorScheme = darkColorScheme(primary = Orange, secondary = Orange, background = Navy, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Navy).padding(if (fullScreen || multiView || youtubeMode) 0.dp else 12.dp)) {
            val landscape = maxWidth > maxHeight
            LaunchedEffect(landscape, youtubeMode, countryMode) {
                if (!youtubeMode && !countryMode) {
                    fullScreen = landscape
                    overlayList = false
                }
            }
            if (showGestureGuide) {
                val guideTransition = rememberInfiniteTransition(label = "gestureGuide")
                val guideShift by guideTransition.animateFloat(initialValue = -8f, targetValue = 8f,
                    animationSpec = infiniteRepeatable(animation = tween(650), repeatMode = RepeatMode.Reverse), label = "gestureShift")
                val guidePulse by guideTransition.animateFloat(initialValue = 0.85f, targetValue = 1.15f,
                    animationSpec = infiniteRepeatable(animation = tween(700), repeatMode = RepeatMode.Reverse), label = "gesturePulse")
                AlertDialog(
                    onDismissRequest = { showGestureGuide = false; context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit().putBoolean("gesture_guide_seen_v2", true).apply() },
                    title = { Text("TV dokunmatik kontrolleri") },
                    text = { Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("◯  ↗  ↘  ↖", fontSize = 30.sp, modifier = Modifier.offset(y = guideShift.dp).graphicsLayer { scaleX = guidePulse; scaleY = guidePulse })
                        Text("Daire çiz: mevcut listenin 10 kanallık bölümü")
                        Text("3 kez dokun: kanal kategorileri")
                        Text("Çift dokun: dikey logolu kanal listesi")
                        Text("2 saniye basılı tutma: yatay logolu kanal şeridi")
                        Text("Sağ kenardan sola çekme: sesli kanal çağırma")
                        Text("Sağ tarafta yukarı/aşağı: ses artırma/azaltma")
                        Text("Sol tarafta yukarı/aşağı: parlaklık artırma/azaltma")
                        Text("Kanal satırına 2 saniye bas: sıralamayı düzenle")
                    } },
                    confirmButton = { TextButton(onClick = { showGestureGuide = false; context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit().putBoolean("gesture_guide_seen_v2", true).apply() }) { Text("Başla") } }
                )
            }
            pendingCountryChannels?.let { pending ->
                AlertDialog(
                    onDismissRequest = { pendingCountryChannels = null },
                    title = { Text("$pendingCountryName • TV listesi hazır") },
                    text = { Text("${pending.size} kanal bulundu. Bu ülkenin kanal listesini Dünya Kanalları bölümünde etkinleştirelim mi? Mevcut Türkiye kanal listeniz değiştirilmeyecek.") },
                    confirmButton = { TextButton(onClick = {
                        countryChannels = pending
                        runCatching { java.io.File(context.filesDir, "world-country.m3u").writeText(serializeM3u(countryChannels), Charsets.UTF_8) }
                        currentCountryName = pendingCountryName
                        voiceQuery = ""; activeCategory = ""; groupPage = 0
                        countryMode = false; countryChannelsMode = true
                        pendingCountryChannels = null
                        pending.firstOrNull()?.let { playChannel(it) }
                        status = "$pendingCountryName kanal listesi etkinleştirildi."
                    }) { Text("Etkinleştir") } },
                    dismissButton = { TextButton(onClick = { pendingCountryChannels = null }) { Text("Şimdi değil") } }
                )
            }
            if (showPlaylistManager) {
                AlertDialog(
                    onDismissRequest = { showPlaylistManager = false },
                    title = { Text("Kanal listelerim") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Orijinal liste ayrı yedeklenir; kişisel listeler bağımsız saklanır.", color = Muted, fontSize = 11.sp)
                            OutlinedTextField(value = profileNameInput, onValueChange = { profileNameInput = it }, label = { Text("Yeni kişisel liste adı") }, singleLine = true)
                            Button(onClick = { savePersonalPlaylist() }, modifier = Modifier.fillMaxWidth(), enabled = channels.isNotEmpty() && profileNameInput.isNotBlank()) { Text("Mevcut kanalları kişisel liste olarak kaydet") }
                            Text("KAYITLI KİŞİSEL LİSTELER", color = Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            if (savedProfileNames.isEmpty()) Text("Henüz kişisel liste kaydedilmedi.", color = Muted, fontSize = 12.sp)
                            else savedProfileNames.forEach { name ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(name, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                                    TextButton(onClick = { loadPersonalPlaylist(name) }) { Text("AÇ", color = Orange) }
                                }
                            }
                            HorizontalDivider(color = Color(0xFF334155))
                            OutlinedButton(onClick = { restoreOriginalPlaylist() }, modifier = Modifier.fillMaxWidth()) { Text("Orijinal Kanal Listesine Geri Dön") }
                        }
                    },
                    confirmButton = { TextButton(onClick = { showPlaylistManager = false }) { Text("Kapat") } }
                )
            }
            editChannel?.let { target ->
                AlertDialog(
                    onDismissRequest = { editChannel = null },
                    title = { Text("Kanal sırasını düzenle") },
                    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(target.name, color = Orange)
                        OutlinedTextField(value = editOrder, onValueChange = { editOrder = it.filter(Char::isDigit) }, label = { Text("Yeni sıra numarası") }, singleLine = true)
                        Text("Yeni sıra numarasını elle girin. Düzenleme tüm kanal görünümlerine uygulanır.", color = Muted, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                editVoiceStep = 1
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Kanalın adını söyleyin")
                                }
                                runCatching { speechLauncher.launch(intent) }.onFailure { status = "Ses tanıma açılamadı" }
                            }) { Icon(Icons.Default.Mic, null); Text("Kanalı söyle") }
                            OutlinedButton(onClick = {
                                editVoiceStep = 2
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Yerleşeceği sıra numarasını söyleyin")
                                }
                                runCatching { speechLauncher.launch(intent) }.onFailure { status = "Ses tanıma açılamadı" }
                            }) { Icon(Icons.Default.Mic, null); Text("Sırayı söyle") }
                        }
                    } },
                    confirmButton = { TextButton(onClick = {
                        val from = channels.indexOfFirst { it.url == target.url }
                        val to = (editOrder.toIntOrNull()?.minus(1) ?: from).coerceIn(0, (channels.size - 1).coerceAtLeast(0))
                        if (from >= 0 && channels.isNotEmpty()) {
                            val reordered = channels.toMutableList()
                            val moved = reordered.removeAt(from)
                            reordered.add(to.coerceAtMost(reordered.size), moved)
                            channels = reordered.mapIndexed { index, channel -> channel.copy(number = index + 1) }
                            selected = channels.indexOfFirst { it.url == target.url }
                        }
                        saveChannels()
                        editChannel = null
                    }) { Text("Kaydet") } },
                    dismissButton = { TextButton(onClick = { editChannel = null }) { Text("İptal") } }
                )
            }
            when {
                xtreamMode -> XtreamImportScreen(
                    isLoading = xtreamLoading,
                    status = xtreamStatus,
                    onImport = { server, username, password ->
                        xtreamLoading = true
                        xtreamStatus = "Xtream sunucusuna bağlanılıyor…"
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { XtreamCodes.fetchLiveChannels(server, username, password) }
                            }
                            result.onSuccess { imported ->
                                val knownUrls = channels.map { it.url }.toHashSet()
                                val additions = imported.filter { knownUrls.add(it.url) }
                                channels = (channels + additions).mapIndexed { index, channel -> channel.copy(number = index + 1) }
                                playlistName = "EDAYAZ + Xtream Codes"
                                saveChannels()
                                status = "Xtream: ${imported.size} kanal alındı, ${additions.size} yeni adres eklendi."
                                xtreamStatus = status
                                xtreamMode = false
                            }.onFailure { error ->
                                xtreamStatus = "Xtream bağlantısı başarısız: ${error.localizedMessage ?: "sunucu yanıtı alınamadı"}"
                            }
                            xtreamLoading = false
                        }
                    },
                    onBack = { xtreamMode = false }
                )
                tvSettingsMode -> TvSettingsScreen(
                    initialScale = tvScaleMode,
                    onScaleChange = { tvScaleMode = it },
                    onSave = { context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit().putInt("tv_scale_mode", tvScaleMode).apply(); status = "TV ayarları kaydedildi."; tvSettingsMode = false },
                    onBack = { tvSettingsMode = false }
                )
                qrTransferMode -> TvQrTransferScreen(
                    context = context,
                    playlist = serializeM3u(channels),
                    countryPlaylist = serializeM3u(countryChannels),
                    worldPlaylist = serializeM3u(worldChannels),
                    favorites = favorites,
                    lockedUrls = lockedChannelUrls,
                    onImport = { payload ->
                        val imported = parseM3u(payload.playlist)
                        val existingUrls = channels.map { it.url }.toHashSet()
                        val additions = imported.filter { existingUrls.add(it.url) }
                        channels = (channels + additions).mapIndexed { index, ch -> ch.copy(number = index + 1) }
                        if (payload.countryPlaylist.isNotBlank()) {
                            val countryImported = parseM3u(payload.countryPlaylist)
                            val countryUrls = countryChannels.map { it.url }.toHashSet()
                            countryChannels = (countryChannels + countryImported.filter { countryUrls.add(it.url) }).mapIndexed { index, ch -> ch.copy(number = index + 1) }
                        }
                        if (payload.worldPlaylist.isNotBlank()) {
                            val worldImported = parseM3u(payload.worldPlaylist)
                            val worldUrls = worldChannels.map { it.url }.toHashSet()
                            worldChannels = (worldChannels + worldImported.filter { worldUrls.add(it.url) }).mapIndexed { index, ch -> ch.copy(number = index + 1) }
                        }
                        favorites = favorites + payload.favorites
                        lockedChannelUrls = lockedChannelUrls + payload.lockedUrls
                        TvProtectionStore.saveLockedUrls(context, lockedChannelUrls)
                        mergeBackupPreferences(payload)
                        java.io.File(context.filesDir, "kanallar.m3u").writeText(serializeM3u(channels), Charsets.UTF_8)
                        if (countryChannels.isNotEmpty()) java.io.File(context.filesDir, "world-country.m3u").writeText(serializeM3u(countryChannels), Charsets.UTF_8)
                        if (worldChannels.isNotEmpty()) java.io.File(context.filesDir, "world-pool.m3u").writeText(serializeM3u(worldChannels), Charsets.UTF_8)
                        status = "QR yedeği eklendi: ${additions.size} yeni kanal; aynı URL'ler atlandı."
                    },
                    onBack = { qrTransferMode = false }
                )
                favoritesMode -> {
                    val favoriteChannels = (channels + worldChannels).distinctBy { it.url }.filter { it.url in favorites && it.url !in lockedChannelUrls }
                    Column(Modifier.fillMaxSize().background(Navy).padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { favoritesMode = false }) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
                            Text("FAVORİ KANALLAR", color = Color.White, fontWeight = FontWeight.Black)
                        }
                        Text("${favoriteChannels.size} favori", color = Orange)
                        ChannelList(favoriteChannels, selected, Modifier.weight(1f), { playChannel(it) }, { editChannel = it; editOrder = it.number.toString() }, favorites,
                            onFavorite = { url -> favorites = if (url in favorites) favorites - url else favorites + url },
                            checkedUrls = lastCheckedUrls, failedUrls = lastFailedUrls)
                    }
                }
                nonworkingMode -> {
                    Column(Modifier.fillMaxSize().background(Navy).padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { nonworkingMode = false }) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
                            Text("ÇALIŞMAYAN KANALLAR", color = Color.White, fontWeight = FontWeight.Black)
                        }
                        Text("Üç ayrı toplu kontrolde başarısız olan kanallar burada listelenir. Yeniden kontrol edilip çalışanlar bu bölümden otomatik çıkar.", color = Muted, fontSize = 11.sp)
                        val failedList = channels.filter { it.url in nonworkingChannelUrls && it.url !in lockedChannelUrls }
                        Text("${failedList.size} kanal", color = Orange, modifier = Modifier.padding(vertical = 8.dp))
                        ChannelList(failedList, selected, Modifier.weight(1f), { playChannel(it) }, { editChannel = it; editOrder = it.number.toString() }, favorites, onFavorite = { url -> favorites = if (url in favorites) favorites - url else favorites + url })
                    }
                }
                batchCheckMode -> {
                    LaunchedEffect(batchCheckMode, batchWorkId) {
                        val id = batchWorkId ?: return@LaunchedEffect
                        while (batchCheckMode) {
                            val info = withContext(Dispatchers.IO) { runCatching { WorkManager.getInstance(context).getWorkInfoById(java.util.UUID.fromString(id)).get() }.getOrNull() }
                            if (info != null) {
                                batchDone = info.progress.getInt("done", batchDone)
                                batchTotal = info.progress.getInt("total", batchTotal)
                                batchFailed = info.progress.getInt("failed", batchFailed)
                                when (info.state) {
                                    WorkInfo.State.ENQUEUED -> batchProgressText = "Wi-Fi bağlantısı bekleniyor veya iş sırada."
                                    WorkInfo.State.RUNNING -> batchProgressText = "Kontrol sürüyor: $batchDone / $batchTotal • Sorunlu: $batchFailed"
                                    WorkInfo.State.SUCCEEDED -> {
                                        batchDone = info.outputData.getInt("total", batchDone)
                                        batchFailed = info.outputData.getInt("failed", batchFailed)
                                        batchCsvPath = info.outputData.getString("csv_path")
                                        batchXlsxPath = info.outputData.getString("xlsx_path")
                                        batchProgressText = "Tamamlandı: $batchDone kanal • Sorunlu: $batchFailed"
                                        val checkPrefs = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE)
                                        nonworkingChannelUrls = checkPrefs.getStringSet("nonworking_channel_urls", emptySet())?.toSet() ?: emptySet()
                                        lastCheckedUrls = checkPrefs.getStringSet("last_check_checked_urls", emptySet())?.toSet() ?: emptySet()
                                        lastFailedUrls = checkPrefs.getStringSet("last_check_failed_urls", emptySet())?.toSet() ?: emptySet()
                                        batchWorkId = null
                                        break
                                    }
                                    WorkInfo.State.FAILED -> { batchProgressText = "Kontrol başarısız. Wi-Fi bağlantısını ve kanal dosyasını kontrol edin."; batchWorkId = null; break }
                                    WorkInfo.State.CANCELLED -> { batchProgressText = "Kontrol durduruldu. Devam et seçeneğiyle kaldığı yerden sürdürebilirsiniz."; batchWorkId = null; break }
                                    else -> Unit
                                }
                            }
                            delay(1000)
                        }
                    }
                    Column(Modifier.fillMaxSize().background(Navy).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { batchCheckMode = false }) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
                            Text("TOPLU KANAL KONTROLÜ", color = Color.White, fontWeight = FontWeight.Black)
                        }
                        Text("Kontrol yalnız Wi-Fi üzerinden yapılır. Mobil veri kullanılmaz. Uygulama arka plandayken ve ekran kapalıyken de sürer.", color = Muted)
                        Text("Kontrol edilecek kanal: ${channels.size}", color = Color.White)
                        Text("Yaklaşık süre: ${(channels.size * when(batchProfile) { 0 -> 3; 2 -> 8; else -> 5 }) / 60} dk", color = Muted)
                        Text("Kontrol hızı", color = Orange, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Hızlı", "Dengeli", "Tasarruflu").forEachIndexed { i, label ->
                                FilterChip(selected = batchProfile == i, onClick = { batchProfile = i }, label = { Text(label) })
                            }
                        }
                        Text(batchProgressText, color = Color.White)
                        if (batchTotal > 0) LinearProgressIndicator(progress = { batchDone.toFloat() / batchTotal.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
                        if (batchWorkId != null) OutlinedButton(onClick = {
                            batchWorkId?.let { id -> runCatching { WorkManager.getInstance(context).cancelWorkById(java.util.UUID.fromString(id)) } }
                            batchWorkId = null
                            batchProgressText = "Duraklatma istendi. Yeniden başlatınca kayıtlı ilerlemeden devam eder."
                        }, modifier = Modifier.fillMaxWidth()) { Text("Kontrolü duraklat") }
                        Button(onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else enqueueBatchCheck()
                        }, enabled = channels.isNotEmpty() && batchWorkId == null, modifier = Modifier.fillMaxWidth()) { Text(if (batchDone > 0) "Kontrolü başlat / sürdür" else "Tüm listeyi kontrol et") }
                        if (batchCsvPath != null) OutlinedButton(onClick = { batchCsvExportLauncher.launch("calismayan_kanallar.csv") }, modifier = Modifier.fillMaxWidth()) { Text("Çalışmayan kanalları CSV olarak kaydet") }
                        if (batchXlsxPath != null) OutlinedButton(onClick = { batchXlsxExportLauncher.launch("calismayan_kanallar.xlsx") }, modifier = Modifier.fillMaxWidth()) { Text("Excel raporunu kaydet") }
                        Text("Rapor yalnızca çalışmayan kanalları, yayın adreslerini ve hata nedenlerini içerir.", color = Muted, fontSize = 11.sp)
                    }
                }
                worldPoolMode -> {
                    val worldCategories = listOf("Tümü") + worldChannels.map { categoryName(it.category) }.distinct().sorted()
                    val worldVisible = worldChannels.filter { ch ->
                        (worldCategory == "Tümü" || categoryName(ch.category) == worldCategory) &&
                            (worldSearch.isBlank() || ch.name.contains(worldSearch, true) || ch.category.contains(worldSearch, true))
                    }
                    Column(Modifier.fillMaxSize().background(Navy).padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { worldPoolMode = false }) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
                            Column(Modifier.weight(1f)) {
                                Text("TÜM DÜNYA KANALLARI", color = Color.White, fontWeight = FontWeight.Black)
                                Text(if (worldLoading) "Dünya listesi yükleniyor…" else "${worldChannels.size} kanal • ${worldVisible.size} sonuç", color = Muted, fontSize = 10.sp)
                            }
                            TextButton(onClick = {
                                if (!worldLoading) scope.launch {
                                    worldLoading = true
                                    val result = withContext(Dispatchers.IO) { runCatching {
                                        val connection = URL("https://iptv-org.github.io/iptv/index.m3u").openConnection() as java.net.HttpURLConnection
                                        connection.connectTimeout = 15000; connection.readTimeout = 45000
                                        try { parseM3u(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }) }
                                        finally { connection.disconnect() }
                                    } }
                                    result.onSuccess { loaded -> worldChannels = loaded.mapIndexed { i, ch -> ch.copy(number = i + 1) }; runCatching { java.io.File(context.filesDir, "world-pool.m3u").writeText(serializeM3u(worldChannels), Charsets.UTF_8) }; worldCategory = "Tümü"; status = "Dünya kanal havuzu: ${loaded.size} kanal" }
                                        .onFailure { status = "Dünya listesi alınamadı: ${it.localizedMessage ?: "bağlantı hatası"}" }
                                    worldLoading = false
                                }
                            }) { Text("Yenile", color = Orange) }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(worldSearch, { worldSearch = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Dünya genelinde kanal ara") })
                            IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli ara", tint = Orange) }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                            items(worldCategories) { cat ->
                                FilterChip(selected = worldCategory == cat, onClick = { worldCategory = cat }, label = { Text(cat) })
                            }
                        }
                        if (worldChannels.isEmpty() && !worldLoading) {
                            Text("Tüm ülkelerin birleşik kanal havuzunu yüklemek için Yenile'ye dokunun.", color = Muted)
                        } else {
                            ChannelList(worldVisible.filter { it.url !in lockedChannelUrls }, selected, Modifier.weight(1f), { playChannel(it) }, { editChannel = it; editOrder = it.number.toString() }, favorites,
                                onFavorite = { url -> favorites = if (url in favorites) favorites - url else favorites + url })
                        }
                    }
                }
                parentalControlMode -> ParentalControlScreen(
                    context = context,
                    channels = channels.map { it.url to it.name },
                    initialLocked = lockedChannelUrls,
                    onSave = { saved ->
                        lockedChannelUrls = saved
                        TvProtectionStore.saveLockedUrls(context, saved)
                        if (streamUrl in saved) { player.stop(); isPlaying = false; status = "Kilitli kanal durduruldu." }
                        parentalControlMode = false
                    },
                    onBack = { parentalControlMode = false }
                )
                countryMode -> CountryMapScreen(
                    onBack = { countryMode = false },
                    onCountrySelected = { code, name ->
                        scope.launch {
                            status = name + " kanal listesi indiriliyor…"
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    val countryCode = code.lowercase(java.util.Locale.ROOT)
                                    val primary = runCatching {
                                        parseM3u(URL("https://iptv-org.github.io/iptv/countries/" + countryCode + ".m3u")
                                            .openConnection().getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() })
                                    }.getOrDefault(emptyList())
                                    if (primary.isNotEmpty()) primary else {
                                        parseM3u(URL("https://nexonic-technologies.github.io/nexonic-iptv/playlists/countries/" + countryCode + ".m3u")
                                            .openConnection().getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() })
                                    }
                                }
                            }
                            result.onSuccess { imported ->
                                if (imported.isEmpty()) status = name + " listesinde kanal bulunamadı"
                                else {
                                    pendingCountryChannels = imported.mapIndexed { index, ch -> ch.copy(number = index + 1) }
                                    pendingCountryName = name
                                    status = "$name listesi hazır. Etkinleştirmek için onayınızı bekliyor."
                                }
                            }.onFailure { status = name + " listesi alınamadı: " + (it.localizedMessage ?: "bağlantı hatası") }
                        }
                    }
                )
                countryChannelsMode -> {
                    val countryCategories = countryChannels.filter { it.url !in lockedChannelUrls }.map { categoryName(it.category) }.distinct().sorted()
                    val countryVisible = countryChannels.filter { ch ->
                        ch.url !in lockedChannelUrls &&
                            (activeCategory.isBlank() || categoryName(ch.category) == activeCategory) &&
                            (voiceQuery.isBlank() || ch.name.contains(voiceQuery, true) || ch.category.contains(voiceQuery, true))
                    }
                    Column(Modifier.fillMaxSize().background(Navy).padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { countryChannelsMode = false; countryMode = true }) {
                                Icon(Icons.Default.ArrowBack, "Ülke seçimine dön", tint = Color.White)
                            }
                            Text(currentCountryName + " • TV KANALLARI", color = Color.White, fontWeight = FontWeight.Black)
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(voiceQuery, { voiceQuery = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Kanal ara") })
                            IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli ara", tint = Orange) }
                            if (voiceQuery.isNotBlank()) IconButton(onClick = { voiceQuery = "" }) { Icon(Icons.Default.Close, "Temizle", tint = Muted) }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                            item { FilterChip(selected = activeCategory.isBlank(), onClick = { activeCategory = "" }, label = { Text("Tümü") }) }
                            items(countryCategories) { category -> FilterChip(selected = activeCategory == category, onClick = { activeCategory = category }, label = { Text(category) }) }
                        }
                        ChannelList(countryVisible, selected, Modifier.weight(1f), { playChannel(it) }, { editChannel = it; editOrder = it.number.toString() }, favorites,
                            onFavorite = { url -> favorites = if (url in favorites) favorites - url else favorites + url })
                    }
                }
                radioMode -> RadioSection(channels.filter { it.category.contains("radio", true) || it.category.contains("radyo", true) }, player, streamUrl, isPlaying, { playRadioStation(it) }, {
                    radioMode = false
                    channels.getOrNull(selected)?.let { playChannel(it) }
                })
                youtubeMode -> YoutubeSection(
                    query = youtubeQuery, onQuery = { youtubeQuery = it }, favorites = favorites,
                    onFavorite = { handle -> favorites = if (handle in favorites) favorites - handle else favorites + handle },
                    onBack = { youtubeMode = false }
                )
                multiView -> MultiViewScreen(
                    channels = pageChannels,
                    page = groupPage + 1,
                    pages = pageCount.coerceAtLeast(1),
                    onPage = { delta -> groupPage = (groupPage + delta).coerceIn(0, (pageCount - 1).coerceAtLeast(0)) },
                    onSelect = { ch -> multiView = false; categoryPicker = false; fullScreen = true; playChannel(ch) },
                    onClose = { multiView = false; categoryPicker = false; player.playWhenReady = true }
                )
                categoryPicker -> CategoryScreen(categories, onSelect = { cat -> activeCategory = cat; groupPage = 0; categoryPicker = false; multiView = true; player.pause() }, onClose = { categoryPicker = false })
                fullScreen -> {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        PlayerSurface(player, Modifier.fillMaxSize(), transitionKey = selected, resizeMode = when (tvScaleMode) { 2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM; 3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL; else -> AspectRatioFrameLayout.RESIZE_MODE_FIT }, forcedAspectRatio = when (tvScaleMode) { 4 -> 16f / 9f; 5 -> 4f / 3f; else -> null })
                        if (!overlayList) GestureLayer(
                            modifier = Modifier.fillMaxSize(),
                            onCircle = { multiView = true; activeCategory = ""; groupPage = 0; overlayList = false; player.pause() },
                            onTap = { playbackControlsVisible = true },
                            onTripleTap = { categoryPicker = true; player.pause() },
                            onLongPress = { overlayList = true; verticalOverlay = false },
                            onSwipe = { direction ->
                                if (unlockedChannels.isNotEmpty()) {
                                    val currentPosition = unlockedChannels.indexOfFirst { it.url == channels.getOrNull(selected)?.url }.coerceAtLeast(0)
                                    val target = (currentPosition + direction).coerceIn(0, unlockedChannels.lastIndex)
                                    unlockedChannels.getOrNull(target)?.let { playChannel(it) }
                                }
                            },
                            onDiagonal = { },
                            onVoice = { if (!screenLocked) startVoiceSearch() },
                            onVolume = { delta ->
                                if (!screenLocked && castActive) TvCastSupport.adjustVolume(context, delta) else if (!screenLocked) {
                                    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (delta < 0f) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                                }
                            },
                            onBrightness = { delta ->
                                if (!screenLocked) (context as? android.app.Activity)?.window?.let { window ->
                                    val attrs = window.attributes
                                    val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                    attrs.screenBrightness = (current + if (delta < 0f) 0.08f else -0.08f).coerceIn(0.05f, 1f)
                                    window.attributes = attrs
                                }
                            },
                            onDoubleTap = { if (!screenLocked) { overlayList = true; verticalOverlay = true } }
                        )
                        if (screenLocked) Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                            Text("EKRAN KİLİTLİ\nAçmak için 2 saniye basılı tutun", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xDD101828)).padding(18.dp))
                        }
                        if (playbackControlsVisible && !overlayList && !screenLocked) {
                            Row(Modifier.align(Alignment.Center).clip(RoundedCornerShape(24.dp))
                                .background(Color(0xDD101828)).padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { if (castActive) TvCastSupport.toggle(context) else if (player.isPlaying) player.pause() else player.play(); playbackControlsVisible = false }) {
                                    Text(if (isPlaying) "Duraklat  II" else "Oynat  >")
                                }
                                IconButton(onClick = { playbackControlsVisible = false }) { Icon(Icons.Default.Close, "Kontrolleri kapat", tint = Color.White) }
                            }
                        }
                        if (!screenLocked) Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("EDAYAZ TV", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { screenLocked = true; overlayList = false; playbackControlsVisible = false }) { Icon(Icons.Default.Lock, "Ekranı kilitle", tint = Orange) }; AndroidView(factory = { TvCastSupport.routeButton(it) }, modifier = Modifier.size(42.dp)); IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli kanal ara", tint = Orange) }; TextButton(onClick = { overlayList = true }) { Text("KANALLAR", color = Orange) }; IconButton(onClick = { fullScreen = false; overlayList = false }) { Icon(Icons.Default.Close, "Tam ekrandan çık", tint = Color.White) } }
                        }
                        if (overlayList && verticalOverlay) {
                            LazyColumn(
                                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(.84f).fillMaxHeight(.78f)
                                    .padding(top = 58.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF0101828))
                                    .border(1.dp, Color(0x667F91A8), RoundedCornerShape(16.dp)),
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(if (voiceQuery.isBlank()) unlockedChannels else visibleChannels, key = { it.number }) { ch ->
                                    ChannelRow(ch, selected == ch.number - 1, Modifier.fillMaxWidth(),
                                        onClick = { overlayList = false; playChannel(ch) },
                                        onLongPress = { editChannel = ch; editOrder = ch.number.toString() },
                                        favorite = ch.url in favorites,
                                        onFavorite = { favorites = if (ch.url in favorites) favorites - ch.url else favorites + ch.url })
                                }
                            }
                        } else if (overlayList) {
                            LazyRow(
                                modifier = Modifier.align(Alignment.BottomCenter)
                                    .fillMaxWidth(.96f).padding(bottom = 18.dp)
                                    .height(88.dp).clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xC9101828))
                                    .border(1.dp, Color(0x667F91A8), RoundedCornerShape(16.dp)),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item {
                                    Column(
                                        Modifier.width(66.dp).fillMaxHeight()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color(0xAA704018))
                                            .border(1.dp, Orange, RoundedCornerShape(9.dp))
                                            .clickable {
                                                overlayList = false
                                                fullScreen = false
                                                countryMode = true
                                            }
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text("🌍", fontSize = 25.sp)
                                        Text("ÜLKE", color = Orange, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                                items(if (voiceQuery.isBlank()) unlockedChannels else visibleChannels) { ch ->
                                    Column(
                                        Modifier.width(66.dp).fillMaxHeight()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected == ch.number - 1) Color(0xAA704018) else Color(0x55303A4A))
                                            .border(1.dp, if (selected == ch.number - 1) Orange else Color.Transparent, RoundedCornerShape(9.dp))
                                            .pointerInput(ch.url) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(false)
                                                    var end = down.position
                                                    var released = false
                                                    var moved = false
                                                    val held = withTimeoutOrNull(2000L) {
                                                        while (!released && !moved) {
                                                            val event = awaitPointerEvent()
                                                            event.changes.forEach { change ->
                                                                end = change.position
                                                                if (!change.pressed) released = true
                                                                if (hypot((end.x-down.position.x).toDouble(), (end.y-down.position.y).toDouble()) > 24.0) moved = true
                                                            }
                                                        }
                                                        false
                                                    } == null
                                                    if (held && !released && !moved) {
                                                        editChannel = ch; editOrder = ch.number.toString()
                                                        while (!released) released = awaitPointerEvent().changes.none { it.pressed }
                                                    } else {
                                                        while (!released) {
                                                            val event = awaitPointerEvent()
                                                            event.changes.forEach { end = it.position; if (!it.pressed) released = true }
                                                        }
                                                        if (!moved) { overlayList = false; playChannel(ch) }
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        if (!ch.logo.isNullOrBlank()) {
                                            AsyncImage(model = ch.logo, contentDescription = ch.name, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)))
                                        } else {
                                            Text(ch.number.toString(), color = Orange, fontSize = 19.sp, fontWeight = FontWeight.Black)
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            ch.name.substringBefore(" HD").substringBefore(" FHD").take(11),
                                            color = Color.White, fontSize = 9.sp, maxLines = 1,
                                            fontWeight = if (selected == ch.number - 1) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("Kısa dokunuş: oynat/duraklat  •  Uzun bas: kanal şeridi  •  Daire: 10'lu görünüm  •  Çapraz: kategoriler", color = Color.White, fontSize = 10.sp,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x99000000)).padding(10.dp))
                        }
                    }
                }
                else -> {
                    Box(
                        Modifier.fillMaxSize().pointerInput(drawerOpen) {
                            var dragStart = androidx.compose.ui.geometry.Offset.Zero
                            var dragTotal = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dragStart = it; dragTotal = 0f },
                                onDragEnd = {
                                    if (!drawerOpen && dragStart.x < size.width * .45f && dragTotal > 72f) drawerOpen = true
                                    else if (drawerOpen && dragTotal < -72f) drawerOpen = false
                                },
                                onHorizontalDrag = { change, amount ->
                                    dragTotal += amount
                                    change.consume()
                                }
                            )
                        }
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("EDAYAZ", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                                        Text(" TV", color = Orange, fontSize = 23.sp, fontWeight = FontWeight.Black)
                                    }
                                    Text("${channels.size} kanal • ${playlistName}", color = Muted, fontSize = 10.sp, maxLines = 1)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AndroidView(factory = { TvCastSupport.routeButton(it) }, modifier = Modifier.size(42.dp))
                                    IconButton(onClick = { drawerOpen = true }) { Icon(Icons.Default.Menu, "Menüyü aç", tint = Orange) }
                                }
                            }
                            if (landscape) {
                                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column(Modifier.weight(1.35f)) {
                                        PlayerSurface(player, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp)), onClick = { fullScreen = true }, transitionKey = selected, resizeMode = when (tvScaleMode) { 2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM; 3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL; else -> AspectRatioFrameLayout.RESIZE_MODE_FIT }, forcedAspectRatio = when (tvScaleMode) { 4 -> 16f / 9f; 5 -> 4f / 3f; else -> null })
                                        Text(status, color = if (isPlaying) Orange else Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 5.dp))
                                        Button(onClick = { fullScreen = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Fullscreen, null); Text(" Tam ekran") }
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(voiceQuery, { voiceQuery = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Kanal ara") })
                                            IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli ara", tint = Orange) }
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                            item { FilterChip(selected = activeCategory.isBlank(), onClick = { activeCategory = "" }, label = { Text("Tümü") }) }
                                            items(categories) { category -> FilterChip(selected = activeCategory == category, onClick = { activeCategory = category }, label = { Text(category) }) }
                                        }
                                        ChannelList(visibleChannels, selected, Modifier.weight(1f), { playChannel(it) }, { editChannel = it; editOrder = it.number.toString() }, favorites,
                                            onFavorite = { url -> favorites = if (url in favorites) favorites - url else favorites + url })
                                    }
                                }
                            } else {
                                Box(Modifier.fillMaxWidth().weight(0.92f).clip(RoundedCornerShape(14.dp))) {
                                    PlayerSurface(player, Modifier.fillMaxSize(), onClick = { fullScreen = true }, transitionKey = selected, resizeMode = when (tvScaleMode) { 2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM; 3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL; else -> AspectRatioFrameLayout.RESIZE_MODE_FIT }, forcedAspectRatio = when (tvScaleMode) { 4 -> 16f / 9f; 5 -> 4f / 3f; else -> null })
                                    GestureLayer(
                                        modifier = Modifier.fillMaxSize(),
                                        onCircle = { multiView = true; activeCategory = ""; groupPage = 0; player.pause() },
                                        onTap = { playbackControlsVisible = true },
                                        onTripleTap = { categoryPicker = true; player.pause() },
                                        onLongPress = { fullScreen = true; overlayList = true; verticalOverlay = false },
                                        onSwipe = { direction ->
                                            if (unlockedChannels.isNotEmpty()) {
                                    val currentPosition = unlockedChannels.indexOfFirst { it.url == channels.getOrNull(selected)?.url }.coerceAtLeast(0)
                                    val target = (currentPosition + direction).coerceIn(0, unlockedChannels.lastIndex)
                                    unlockedChannels.getOrNull(target)?.let { playChannel(it) }
                                }
                                        },
                                        onDiagonal = { },
                                        onVoice = { startVoiceSearch() },
                                        onVolume = { delta ->
                                            if (castActive) TvCastSupport.adjustVolume(context, delta) else {
                                                val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                                                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (delta < 0f) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                                            }
                                        },
                                        onBrightness = { delta ->
                                            (context as? android.app.Activity)?.window?.let { window ->
                                                val attrs = window.attributes
                                                val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                                attrs.screenBrightness = (current + if (delta < 0f) 0.08f else -0.08f).coerceIn(0.05f, 1f)
                                                window.attributes = attrs
                                            }
                                        },
                                        onDoubleTap = { fullScreen = true; overlayList = true; verticalOverlay = true }
                                    )
                                    if (playbackControlsVisible) {
                                        Row(Modifier.align(Alignment.Center).clip(RoundedCornerShape(22.dp))
                                            .background(Color(0xDD101828)).padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically) {
                                            Button(onClick = { if (castActive) TvCastSupport.toggle(context) else if (player.isPlaying) player.pause() else player.play(); playbackControlsVisible = false }) {
                                                Text(if (isPlaying) "Duraklat  II" else "Oynat  >")
                                            }
                                            IconButton(onClick = { playbackControlsVisible = false }) {
                                                Icon(Icons.Default.Close, "Kontrolleri kapat", tint = Color.White)
                                            }
                                        }
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(status, color = if (isPlaying) Orange else Muted, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(epgStatus, color = Muted, fontSize = 9.sp, maxLines = 1)
                                    activeEpgProgramme?.let { Text("ŞİMDİ: ${it.title}", color = Color(0xFF24DCC8), fontSize = 10.sp, maxLines = 1) }
                                    TextButton(onClick = { epgPicker.launch(arrayOf("application/xml", "text/xml", "application/octet-stream", "*/*")) }) { Text("EPG yükle", color = Orange, fontSize = 10.sp) }
                                    TextButton(onClick = { openTvSchedule() }) { Text("Yayın akışı", color = Orange, fontSize = 10.sp) }
                                    IconButton(onClick = { fullScreen = true }) { Icon(Icons.Default.Fullscreen, "Tam ekran", tint = Orange) }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(value = voiceQuery, onValueChange = { voiceQuery = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Kanal ara") })
                                    IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli ara", tint = Orange) }
                                    if (voiceQuery.isNotBlank()) IconButton(onClick = { voiceQuery = "" }) { Icon(Icons.Default.Close, "Aramayı temizle", tint = Muted) }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                                    item { FilterChip(selected = activeCategory.isBlank(), onClick = { activeCategory = ""; groupPage = 0 }, label = { Text("Tümü") }) }
                                    items(categories) { category -> FilterChip(selected = activeCategory == category, onClick = { activeCategory = category; groupPage = 0 }, label = { Text(category) }) }
                                }
                                Text("${visibleChannels.size} kanal", color = Muted, fontSize = 10.sp)
                                ChannelList(visibleChannels, selected, Modifier.weight(1.08f), { playChannel(it) }, { editChannel = it; editOrder = it.number.toString() }, favorites,
                                    onFavorite = { url -> favorites = if (url in favorites) favorites - url else favorites + url })
                            }
                        }
                        if (drawerOpen) {
                            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { drawerOpen = false })
                            Column(
                                Modifier.align(Alignment.CenterStart).fillMaxHeight().widthIn(max = 320.dp).fillMaxWidth(.82f)
                                    .background(Panel).padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("EDAYAZ TV • MENÜ", color = Orange, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { drawerOpen = false }) { Icon(Icons.Default.Close, "Menüyü kapat", tint = Color.White) }
                                }
                                HorizontalDivider(color = Color(0xFF334155))
                                Text("TELEVİZYON", color = Orange, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                NavigationDrawerItem(label = { Text("Türkiye Kanalları") }, selected = false, onClick = { drawerOpen = false; radioMode = false; youtubeMode = false; countryMode = false; countryChannelsMode = false }, icon = { Text("🇹🇷") })
                                NavigationDrawerItem(label = { Text("Dünya Kanalları • Ülke seç") }, selected = false, onClick = { drawerOpen = false; countryChannelsMode = false; countryMode = true; worldPoolMode = false; fullScreen = false }, icon = { Text("🌍") })
                                NavigationDrawerItem(label = { Text("Tüm Dünya Kanalları") }, selected = false, onClick = {
                                    drawerOpen = false; countryMode = false; countryChannelsMode = false; worldPoolMode = true
                                    if (worldChannels.isEmpty() && !worldLoading) scope.launch {
                                        worldLoading = true
                                        val result = withContext(Dispatchers.IO) { runCatching {
                                            val connection = URL("https://iptv-org.github.io/iptv/index.m3u").openConnection() as java.net.HttpURLConnection
                                            connection.connectTimeout = 15000; connection.readTimeout = 45000
                                            try { parseM3u(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }) }
                                            finally { connection.disconnect() }
                                        } }
                                        result.onSuccess { loaded -> worldChannels = loaded.mapIndexed { i, ch -> ch.copy(number = i + 1) }; runCatching { java.io.File(context.filesDir, "world-pool.m3u").writeText(serializeM3u(worldChannels), Charsets.UTF_8) }; status = "Dünya kanal havuzu: ${loaded.size} kanal" }
                                            .onFailure { status = "Dünya listesi alınamadı: ${it.localizedMessage ?: "bağlantı hatası"}" }
                                        worldLoading = false
                                    }
                                }, icon = { Text("🌐") })
                                NavigationDrawerItem(label = { Text("Yayın Akışı • TV rehberi") }, selected = false, onClick = { drawerOpen = false; openTvSchedule() }, icon = { Text("▤") })
                                NavigationDrawerItem(label = { Text("Xtream Codes") }, selected = false, onClick = { drawerOpen = false; radioMode = false; youtubeMode = false; fullScreen = false; xtreamMode = true }, icon = { Text("XT") })
                                HorizontalDivider(color = Color(0xFF334155))
                                Text("DİĞER MEDYA", color = Orange, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                NavigationDrawerItem(label = { Text("YouTube") }, selected = false, onClick = { drawerOpen = false; radioMode = false; youtubeMode = true }, icon = { Text("▶") })
                                NavigationDrawerItem(label = { Text("Radyo") }, selected = false, onClick = { drawerOpen = false; youtubeMode = false; player.pause(); radioMode = true }, icon = { Text("♫") })
                                NavigationDrawerItem(label = { Text("Sesli kanal ara") }, selected = false, onClick = { drawerOpen = false; startVoiceSearch() }, icon = { Icon(Icons.Default.Mic, null) })
                                NavigationDrawerItem(label = { Text("kanallar.m3u yükle") }, selected = false, onClick = { drawerOpen = false; picker.launch(arrayOf("audio/x-mpegurl", "application/x-mpegURL", "text/plain", "*/*")) }, icon = { Icon(Icons.Default.Search, null) })
                                NavigationDrawerItem(label = { Text("QR ile cihazlar arası aktarım") }, selected = false, onClick = { drawerOpen = false; qrTransferMode = true }, icon = { Text("▦") })
                                NavigationDrawerItem(label = { Text("Tam yedek oluştur / paylaş") }, selected = false, onClick = {
                                    drawerOpen = false
                                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.ROOT).format(java.util.Date())
                                    fullBackupExportLauncher.launch("EDAYAZ_TV_Tam_Yedek_$stamp.zip")
                                }, icon = { Text("⬆") })
                                NavigationDrawerItem(label = { Text("Tam yedek ekle") }, selected = false, onClick = { drawerOpen = false; fullBackupImportLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }, icon = { Text("⬇") })
                                NavigationDrawerItem(label = { Text("TV Ayarları") }, selected = false, onClick = { drawerOpen = false; tvSettingsMode = true }, icon = { Text("⚙") })
                                NavigationDrawerItem(label = { Text("Favoriler") }, selected = false, onClick = { drawerOpen = false; favoritesMode = true }, icon = { Icon(Icons.Default.Favorite, null, tint = Orange) })
                                NavigationDrawerItem(label = { Text("Çalışmayan Kanallar") }, selected = false, onClick = { drawerOpen = false; nonworkingChannelUrls = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getStringSet("nonworking_channel_urls", emptySet())?.toSet() ?: emptySet(); nonworkingMode = true }, icon = { Text("⚠") })
                                NavigationDrawerItem(label = { Text("Toplu kanal kontrolü (Wi-Fi)") }, selected = false, onClick = { drawerOpen = false; batchCheckMode = true; batchWorkId = null; batchProgressText = "Henüz kontrol başlatılmadı." }, icon = { Text("✓") })
                                NavigationDrawerItem(label = { Text("Ebeveyn kontrolü / Kanal kilidi") }, selected = false, onClick = { drawerOpen = false; parentalControlMode = true }, icon = { Text("🔒") })
                                NavigationDrawerItem(label = { Text("Kanal listelerim / Orijinale dön") }, selected = false, onClick = { drawerOpen = false; refreshPlaylistProfiles(); showPlaylistManager = true }, icon = { Text("≡") })
                                NavigationDrawerItem(label = { Text("Kanal sırasını kaydet") }, selected = false, onClick = { saveChannels(); drawerOpen = false }, icon = { Text("K") })
                                NavigationDrawerItem(label = { Text("Listeyi dışa aktar") }, selected = false, onClick = { exportLauncher.launch("kanallar.m3u"); drawerOpen = false }, icon = { Text("D") })
                                Text("YAYIN ADRESİ", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                UrlControls(streamUrl, { streamUrl = it }, { drawerOpen = false; playUrl() }, { player.pause() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureLayer(
    modifier: Modifier, onCircle: () -> Unit, onTap: () -> Unit, onLongPress: () -> Unit,
    onSwipe: (Int) -> Unit, onDiagonal: () -> Unit, onVoice: () -> Unit,
    onVolume: (Float) -> Unit, onBrightness: (Float) -> Unit, onDoubleTap: () -> Unit, onTripleTap: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tapCount by remember { mutableIntStateOf(0) }
    var tapJob by remember { mutableStateOf<Job?>(null) }
    Box(modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(false)
            var last = down.position
            var released = false
            var moved = false
            var pathLength = 0f
            var releasedAt = down.uptimeMillis
            var minX = last.x; var maxX = last.x; var minY = last.y; var maxY = last.y
            while (!released) {
                val event = awaitPointerEvent()
                event.changes.forEach { change ->
                    val p = change.position
                    pathLength += hypot((p.x-last.x).toDouble(),(p.y-last.y).toDouble()).toFloat()
                    minX = minOf(minX,p.x); maxX = maxOf(maxX,p.x); minY = minOf(minY,p.y); maxY = maxOf(maxY,p.y)
                    if (hypot((p.x-down.position.x).toDouble(),(p.y-down.position.y).toDouble()) > 22.0) moved = true
                    last = p
                    if (!change.pressed) { released = true; releasedAt = change.uptimeMillis }
                }
            }
            val dx = last.x-down.position.x; val dy = last.y-down.position.y
            if (!moved && releasedAt - down.uptimeMillis >= 2000L) { tapJob?.cancel(); tapCount = 0; onLongPress(); return@awaitEachGesture }
            if (!moved) {
                tapCount = (tapCount+1).coerceAtMost(3)
                val count = tapCount
                tapJob?.cancel()
                tapJob = scope.launch { delay(360); when(count) { 1 -> onTap(); 2 -> onDoubleTap(); else -> onTripleTap() }; tapCount = 0 }
                return@awaitEachGesture
            }
            tapJob?.cancel(); tapCount = 0
            val w = maxX-minX; val h = maxY-minY
            val closed = hypot((last.x-down.position.x).toDouble(),(last.y-down.position.y).toDouble()) < max(w,h)*.30
            val circle = w > 70.dp.toPx() && h > 70.dp.toPx() && w/h.coerceAtLeast(1f) in .55f..1.8f && pathLength > (w+h)*1.05f
            if (closed && circle) { onCircle(); return@awaitEachGesture }
            when {
                down.position.x > size.width*.78f && dx < -size.width*.12f && abs(dy)<abs(dx)*1.4f -> onVoice()
                abs(dy)>size.height*.12f && abs(dy)>abs(dx)*1.2f -> if(down.position.x>size.width*.5f) onVolume(dy) else onBrightness(dy)
                abs(dx)>size.width*.18f && abs(dx)>abs(dy)*1.25f -> onSwipe(if(dx<0f) 1 else -1)
                else -> onDiagonal()
            }
        }
    })
}

@Composable
private fun PlayerSurface(
    player: ExoPlayer,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    transitionKey: Int = -1,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT,
    forcedAspectRatio: Float? = null
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val cubeRotation = remember { Animatable(0f) }
    var previousKey by remember { mutableIntStateOf(transitionKey) }
    LaunchedEffect(transitionKey) {
        if (transitionKey >= 0 && previousKey >= 0 && transitionKey != previousKey) {
            val direction = if (transitionKey > previousKey) 1f else -1f
            cubeRotation.animateTo(direction * 82f, animationSpec = tween(150))
            cubeRotation.snapTo(-direction * 82f)
            cubeRotation.animateTo(0f, animationSpec = tween(190))
        }
        previousKey = transitionKey
    }
    Box(
        modifier.graphicsLayer {
            rotationY = cubeRotation.value
            cameraDistance = 12f * density.density
        }.background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply {
                setPlayer(player); useController = onClick == null; this.resizeMode = resizeMode
                findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)?.let { frame -> forcedAspectRatio?.let(frame::setAspectRatio) }
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            } },
            update = { view ->
                view.setPlayer(player); view.useController = onClick == null; view.resizeMode = resizeMode
                view.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame)?.let { frame -> forcedAspectRatio?.let(frame::setAspectRatio) }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (onClick != null) Box(Modifier.fillMaxSize().clickable(onClick = onClick))
    }
}

@Composable
private fun UrlControls(url: String, onUrl: (String) -> Unit, onPlay: () -> Unit, onPause: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(value = url, onValueChange = onUrl, modifier = Modifier.weight(1f), singleLine = true,
            placeholder = { Text("Yayın adresi") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        Button(onClick = onPlay, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Oynat") }
        IconButton(onClick = onPause) { Icon(Icons.Default.Close, "Durdur", tint = Muted) }
    }
}

@Composable
private fun ChannelListHeader() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("SIRA", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
        Text("LOGO", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(50.dp))
        Text("KANAL ADI", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChannelList(
    channels: List<TvChannel>, selected: Int, modifier: Modifier,
    onSelect: (TvChannel) -> Unit, onLongPress: (TvChannel) -> Unit,
    favorites: Set<String> = emptySet(), onFavorite: (String) -> Unit = {},
    checkedUrls: Set<String> = emptySet(), failedUrls: Set<String> = emptySet()
) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE)
    val checked = if (checkedUrls.isEmpty()) prefs.getStringSet("last_check_checked_urls", emptySet())?.toSet() ?: emptySet() else checkedUrls
    val failed = if (failedUrls.isEmpty()) prefs.getStringSet("last_check_failed_urls", emptySet())?.toSet() ?: emptySet() else failedUrls
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        item { ChannelListHeader() }
        items(channels, key = { it.url }) { ch ->
            ChannelRow(ch, selected == ch.number - 1, Modifier.fillMaxWidth(), { onSelect(ch) }, { onLongPress(ch) },
                favorite = ch.url in favorites, onFavorite = { onFavorite(ch.url) },
                health = if (ch.url in failed) 2 else if (ch.url in checked) 1 else 0)
        }
    }
}

private fun countryFlag(raw: String): String {
    val value = raw.trim().uppercase(java.util.Locale.ROOT)
    val code = when (value) {
        "TURKEY", "TÜRKIYE", "TURKIYE" -> "TR"
        "UNITED STATES", "USA" -> "US"
        "UNITED KINGDOM", "UK" -> "GB"
        "GERMANY", "DEUTSCHLAND" -> "DE"
        "FRANCE" -> "FR"
        "ITALY" -> "IT"
        "SPAIN" -> "ES"
        "RUSSIA" -> "RU"
        "JAPAN" -> "JP"
        "CHINA" -> "CN"
        "BRAZIL" -> "BR"
        "INDIA" -> "IN"
        "CANADA" -> "CA"
        "AUSTRALIA" -> "AU"
        else -> value.takeIf { it.matches(Regex("[A-Z]{2}")) }.orEmpty()
    }
    if (!code.matches(Regex("[A-Z]{2}"))) return ""
    return code.map { String(Character.toChars(0x1F1E6 + it.code - 'A'.code)) }.joinToString("")
}

@Composable
private fun ChannelRow(ch: TvChannel, selected: Boolean, modifier: Modifier, onClick: () -> Unit, onLongPress: () -> Unit = {}, favorite: Boolean = false, onFavorite: () -> Unit = {}, health: Int = 0) {
    Row(modifier.clip(RoundedCornerShape(11.dp)).background(if (selected) Color(0xFF382719) else Panel)
        .border(1.dp, if (selected) Orange else Color(0xFF263449), RoundedCornerShape(11.dp))
        .pointerInput(ch.url) {
            awaitEachGesture {
                val down = awaitFirstDown(false)
                var end = down.position
                var released = false
                var moved = false
                val held = withTimeoutOrNull(2000L) {
                    while (!released && !moved) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { change ->
                            end = change.position
                            if (!change.pressed) released = true
                            if (hypot((end.x - down.position.x).toDouble(), (end.y - down.position.y).toDouble()) > 24.0) moved = true
                        }
                    }
                    false
                } == null
                if (held && !released && !moved) {
                    onLongPress()
                    while (!released) released = awaitPointerEvent().changes.none { it.pressed }
                } else {
                    while (!released) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { end = it.position; if (!it.pressed) released = true }
                    }
                    if (!moved) onClick()
                }
            }
        }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ch.number.toString().padStart(3, '0'), color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
        if (!ch.logo.isNullOrBlank()) {
            AsyncImage(model = ch.logo, contentDescription = "${ch.name} orijinal kanal logosu", modifier = Modifier.size(40.dp).clip(RoundedCornerShape(7.dp)))
        } else {
            // Logo doğrulanamadıysa sahte/başka kanal logosu göstermeyip alanı boş bırak.
            Spacer(Modifier.size(40.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
        }
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(when (health) { 2 -> Color(0xFFE05252); 1 -> Color(0xFF36C979); else -> Color(0xFFE6B84A) }))
        IconButton(onClick = onFavorite, modifier = Modifier.size(32.dp)) {
            Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favori", tint = if (favorite) Orange else Muted)
        }
        if (selected) Text("●", color = Orange)
    }
}

@Composable
private fun CategoryScreen(categories: List<String>, onSelect: (String) -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Navy).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Text("KATEGORİ SEÇ", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(categories) { category ->
                Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(15.dp)).background(Panel).border(1.dp, Color(0xFF334155), RoundedCornerShape(15.dp)).clickable { onSelect(category) }.padding(14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(category, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
private fun MultiViewScreen(channels: List<TvChannel>, page: Int, pages: Int, onPage: (Int) -> Unit, onSelect: (TvChannel) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val landscapeGrid = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val players = remember(channels.map { it.url }) {
        channels.map { ExoPlayer.Builder(context.applicationContext).build().apply { volume = 0f } }
    }
    var audioIndex by remember(channels) { mutableIntStateOf(-1) }
    DisposableEffect(players) {
        players.forEachIndexed { index, p ->
            channels.getOrNull(index)?.let { ch -> runCatching { p.setMediaItem(MediaItem.fromUri(ch.url)); p.volume = 0f; p.prepare(); p.playWhenReady = true } }
        }
        onDispose { players.forEach { runCatching { it.release() } } }
    }
    Column(Modifier.fillMaxSize().background(Navy).padding(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("CANLI ÇOKLU İZLEME", color = Color.White, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text("$page / $pages", color = Muted)
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, null, tint = Color.White) }
        }
        var dragDistance by remember { mutableFloatStateOf(0f) }
        LazyVerticalGrid(columns = GridCells.Fixed(if (landscapeGrid) 5 else 2), modifier = Modifier.weight(1f).pointerInput(page, pages) {
            detectHorizontalDragGestures(onDragEnd = {
                if (dragDistance < -70f) onPage(1) else if (dragDistance > 70f) onPage(-1)
                dragDistance = 0f
            }) { change, amount -> change.consume(); dragDistance += amount }
        }, contentPadding = PaddingValues(3.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(channels.size) { i ->
                val ch = channels[i]
                fun tapTile() {
                    if (audioIndex == i) onSelect(ch)
                    else {
                        audioIndex = i
                        players.forEachIndexed { idx, p -> p.volume = if (idx == i) 1f else 0f }
                    }
                }
                Column(Modifier.clip(RoundedCornerShape(10.dp)).background(Panel).border(1.dp, if (audioIndex == i) Orange else Color(0xFF34445A), RoundedCornerShape(10.dp))) {
                    AndroidView(factory = { ctx -> PlayerView(ctx).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; setPlayer(players[i]) } }, update = { it.setPlayer(players[i]) }, modifier = Modifier.fillMaxWidth().aspectRatio(16f/9f).clickable { tapTile() })
                    Row(Modifier.fillMaxWidth().clickable { tapTile() }.padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(ch.name, color = Color.White, fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            audioIndex = if (audioIndex == i) -1 else i
                            players.forEachIndexed { idx, p -> p.volume = if (idx == audioIndex) 1f else 0f }
                        }, modifier = Modifier.size(30.dp)) {
                            Icon(if (audioIndex == i) Icons.Default.VolumeUp else Icons.Default.VolumeOff, null, tint = if (audioIndex == i) Orange else Muted)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            OutlinedButton(onClick = { onPage(-1) }, enabled = page > 1) { Text("← Önceki 10") }
            OutlinedButton(onClick = { onPage(1) }, enabled = page < pages) { Text("Sonraki 10 →") }
        }
    }
}

@Composable
private fun YoutubeSection(query: String, onQuery: (String) -> Unit, favorites: Set<String>, onFavorite: (String) -> Unit, onBack: () -> Unit) {
    val playlistUrl = "https://www.youtube.com/playlist?list=PLDqeHyMqCZ2xUIg82higJdctXBHjB6baQ"
    val context = LocalContext.current
    val lastUrl = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).getString("youtube_last_url", playlistUrl) ?: playlistUrl
    var speed by remember { mutableFloatStateOf(1f) }
    var speedMenu by remember { mutableStateOf(false) }
    var scaleMenu by remember { mutableStateOf(false) }
    var gestureHint by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember { mutableStateOf("YouTube") }
    var loaded by remember { mutableStateOf(false) }
    BackHandler {
        if (webViewRef?.canGoBack() == true) webViewRef?.goBack() else onBack()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val landscape = maxWidth > maxHeight
        Column(Modifier.fillMaxSize()) {
            if (!landscape || landscape) {
                Row(Modifier.fillMaxWidth().background(Navy), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() else onBack() }) {
                        Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White)
                    }
                    Text(pageTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                    IconButton(onClick = { webViewRef?.loadUrl(playlistUrl) }) { Icon(Icons.Default.Search, "Oynatma listesine dön", tint = Orange) }
                    IconButton(onClick = { webViewRef?.evaluateJavascript("document.querySelector('video')?.requestFullscreen()", null) }) {
                        Icon(Icons.Default.Fullscreen, "Tam ekran", tint = Orange)
                    }
                    IconButton(onClick = onBack) { Icon(Icons.Default.Close, "Ana menü", tint = Color.White) }
                }
            }
            Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton(onClick = { speedMenu = true }) { Text("Hız ${speed}x ▾", color = Orange, fontSize = 11.sp) }
                    DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                        listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { rate ->
                            DropdownMenuItem(text = { Text("${rate}x" + if (rate == 1f) " • Normal" else "") }, onClick = {
                                speed = rate; speedMenu = false
                                webViewRef?.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.playbackRate=" + rate + ")", null)
                            })
                        }
                    }
                }
                Box {
                    TextButton(onClick = { scaleMenu = true }) { Text("Görüntü ▾", color = Color.White, fontSize = 11.sp) }
                    DropdownMenu(expanded = scaleMenu, onDismissRequest = { scaleMenu = false }) {
                        listOf("contain" to "Sığdır", "cover" to "Doldur", "fill" to "Genişlet", "none" to "Orijinal").forEach { (fit, label) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                scaleMenu = false
                                webViewRef?.evaluateJavascript("document.querySelectorAll('video').forEach(v=>{v.style.objectFit='" + fit + "';v.style.width='100%';v.style.height='100%'})", null)
                            })
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    webViewRef?.evaluateJavascript("(function(){var b=[...document.querySelectorAll('button,[role=button]')].find(x=>/download|indir/i.test((x.getAttribute('aria-label')||'')+' '+(x.innerText||'')));if(b)b.click();else alert('YouTube bu video için resmî indirme sunmuyor.');})();", null)
                }) { Text("İndir", color = Orange, fontSize = 10.sp) }
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadsImagesAutomatically = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.setSupportMultipleWindows(true)
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(true)
                        settings.userAgentString = settings.userAgentString.replace("; wv", "")
                        webChromeClient = object : WebChromeClient() {
                            private var fullscreenView: View? = null
                            private var fullscreenCallback: CustomViewCallback? = null
                            private var previousUiVisibility: Int = 0
                            override fun onReceivedTitle(view: WebView?, title: String?) { pageTitle = title ?: "YouTube" }
                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null || fullscreenView != null) { callback?.onCustomViewHidden(); return }
                                val activity = ctx as? android.app.Activity ?: return
                                val decor = activity.window.decorView as ViewGroup
                                fullscreenView = view
                                fullscreenCallback = callback
                                previousUiVisibility = decor.systemUiVisibility
                                (view.parent as? ViewGroup)?.removeView(view)
                                decor.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                                decor.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
                            }
                            override fun onHideCustomView() {
                                val activity = ctx as? android.app.Activity
                                fullscreenView?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
                                fullscreenView = null
                                fullscreenCallback?.onCustomViewHidden()
                                fullscreenCallback = null
                                activity?.window?.decorView?.systemUiVisibility = previousUiVisibility
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE).edit().putString("youtube_last_url", url).apply()
                                view?.evaluateJavascript("document.querySelectorAll('video').forEach(v=>v.playbackRate=" + speed + ")", null)
                                view?.evaluateJavascript("""(function(){
                                    const key='edayaz_tv_time_'+location.pathname;
                                    function attach(){
                                        document.querySelectorAll('video').forEach(v=>{
                                            if(v.dataset.edayazTimeHook)return;
                                            v.dataset.edayazTimeHook='1';
                                            const saved=Number(localStorage.getItem(key)||0);
                                            if(saved>0&&Math.abs(v.currentTime-saved)>2&&saved<v.duration)v.currentTime=saved;
                                            v.addEventListener('timeupdate',()=>localStorage.setItem(key,String(v.currentTime)));
                                        });
                                    }
                                    attach();
                                    new MutationObserver(attach).observe(document.documentElement,{childList:true,subtree:true});
                                })();""", null)
                            }
                        }
                        webViewRef = this
                        loadUrl(lastUrl)
                    }
                },
                update = { view ->
                    webViewRef = view
                    if (!loaded) { loaded = true; if (view.url.isNullOrBlank()) view.loadUrl(lastUrl) }
                },
                modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(false)
                        val width = size.width.toFloat()
                        var previousY = down.position.y
                        var total = 0f
                        var ended = false
                        while (!ended) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { change ->
                                val dy = change.position.y - previousY
                                previousY = change.position.y
                                total += dy
                                if (kotlin.math.abs(total) > 18f) {
                                    if (down.position.x > width * 0.66f) {
                                        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (dy < 0f) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                                        gestureHint = "Ses"
                                    } else if (down.position.x < width * 0.34f) {
                                        (context as? android.app.Activity)?.window?.let { window ->
                                            val attrs = window.attributes
                                            val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                            attrs.screenBrightness = (current + if (dy < 0f) 0.035f else -0.035f).coerceIn(0.05f, 1f)
                                            window.attributes = attrs
                                        }
                                        gestureHint = "Parlaklık"
                                    }
                                }
                                if (!change.pressed) ended = true
                            }
                        }
                    }
                }
            )
            if (gestureHint.isNotBlank()) {
                LaunchedEffect(gestureHint) { delay(650); gestureHint = "" }
                Text(gestureHint, color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally).background(Color(0xCC101828), RoundedCornerShape(16.dp)).padding(14.dp))
            }
        }
    }
}


@Composable
private fun RadioSection(channels: List<TvChannel>, player: ExoPlayer, selectedUrl: String, isPlaying: Boolean, onPlay: (TvChannel) -> Unit, onBack: () -> Unit) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE) }
    val spectrum = remember { mutableStateListOf<Float>().apply { repeat(40) { add(0.06f) } } }
    var permissionGranted by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permissionGranted = it }
    var active by remember { mutableStateOf<TvChannel?>(null) }
    var radioRegion by remember { mutableStateOf("Türkiye") }
    var worldCountryCode by remember { mutableStateOf("") }
    var worldCountryName by remember { mutableStateOf("") }
    var showWorldMap by remember { mutableStateOf(false) }
    var radioChannels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var radioLoading by remember { mutableStateOf(false) }
    var radioStatus by remember { mutableStateOf("Türkiye radyo istasyonları hazırlanıyor…") }
    var visualizerStyle by remember { mutableIntStateOf(prefs.getInt("radio_visualizer_style", 0).coerceIn(0, 5)) }
    var search by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf("Tümü") }
    val filters = listOf("Tümü", "Türkçe Pop", "Pop", "Rock", "Jazz", "Türkü", "Arabesk", "Klasik", "Halk Müziği", "Elektronik", "Dans", "Hip-Hop", "Dini")
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) { search = spoken.trim(); radioStatus = "Sesli arama: $search" }
        }
    }
    val radioVoicePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Radyo adı veya müzik türü söyleyin")
            }
            runCatching { speechLauncher.launch(intent) }.onFailure { radioStatus = "Sesli arama başlatılamadı" }
        } else radioStatus = "Sesli arama için mikrofon izni gerekli"
    }
    fun startRadioVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Radyo adı veya müzik türü söyleyin")
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) runCatching { speechLauncher.launch(intent) }
        else radioVoicePermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    val radioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Dosya okunamadı")
        }.onSuccess { data ->
            runCatching { parseM3u(data) }.onSuccess { parsed ->
                val radioOnly = parsed.filter { station ->
                    val group = station.category.lowercase()
                    val name = station.name.lowercase()
                    val radioGroup = listOf("radio", "radyo", "fm", "music", "müzik", "audio").any(group::contains) ||
                        Regex("\\b(fm|radio|radyo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(name)
                    val looksLikeTv = Regex("\\b(tv|television|iptv|video)\\b", RegexOption.IGNORE_CASE).containsMatchIn(name) ||
                        Regex("\\b(tv|television|iptv|video)\\b", RegexOption.IGNORE_CASE).containsMatchIn(group)
                    radioGroup && !looksLikeTv
                }
                if (radioOnly.isEmpty()) {
                    radioStatus = "Bu dosyada radyo olarak doğrulanabilen istasyon bulunamadı. TV listesi korunuyor."
                } else {
                    radioChannels = radioOnly.mapIndexed { index, station -> station.copy(number = index + 1) }
                    runCatching { java.io.File(context.filesDir, "radyo.m3u").writeText(serializeM3u(radioChannels), Charsets.UTF_8) }
                    active = null
                    radioStatus = "${radioOnly.size} radyo istasyonu içe aktarıldı"
                }
            }.onFailure { radioStatus = "Radyo listesi okunamadı: ${it.localizedMessage ?: "dosya hatası"}" }
        }
    }
    LaunchedEffect(radioRegion, worldCountryCode) {
        radioLoading = true
        val saved = java.io.File(context.filesDir, "radyo.m3u")
        val local = if (radioRegion == "Türkiye" && saved.exists()) runCatching { parseM3u(saved.readText(Charsets.UTF_8)) }.getOrDefault(emptyList()) else emptyList()
        val found = if (local.isNotEmpty()) local.mapIndexed { index, station -> station.copy(number = index + 1) }
            else if (radioRegion == "Dünya" && worldCountryCode.isBlank()) emptyList()
            else withContext(Dispatchers.IO) { runCatching { fetchRadioBrowserStations(if (radioRegion == "Türkiye") "TR" else worldCountryCode, if (radioRegion == "Türkiye") "Türkiye" else worldCountryName) }.getOrDefault(emptyList()) }
        radioChannels = found
        radioLoading = false
        radioStatus = when {
            radioRegion == "Dünya" && worldCountryCode.isBlank() -> "Haritadan bir ülke seçin."
            found.isEmpty() -> "Bu ülke için radyo istasyonu bulunamadı veya dizine ulaşılamadı."
            else -> "${found.size} radyo istasyonu bulundu"
        }
    }
    LaunchedEffect(radioChannels, selectedUrl) {
        active = radioChannels.firstOrNull { it.url == selectedUrl }
            ?: active?.takeIf { selected -> radioChannels.any { it.url == selected.url } }
            ?: radioChannels.firstOrNull { it.url == prefs.getString("radio_last_station_url", null) }
            ?: radioChannels.firstOrNull()
    }
    DisposableEffect(player.audioSessionId, permissionGranted, isPlaying) {
        var visualizer: android.media.audiofx.Visualizer? = null
        if (permissionGranted && isPlaying && player.audioSessionId > 0) {
            runCatching {
                visualizer = android.media.audiofx.Visualizer(player.audioSessionId).apply {
                    captureSize = android.media.audiofx.Visualizer.getCaptureSizeRange()[1]
                    setDataCaptureListener(object : android.media.audiofx.Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: android.media.audiofx.Visualizer?, data: ByteArray?, samplingRate: Int) { }
                        override fun onFftDataCapture(v: android.media.audiofx.Visualizer?, data: ByteArray?, samplingRate: Int) {
                            if (data == null || data.size < 8) return
                            val bins = 40
                            val next = (0 until bins).map { index ->
                                val bin = (index + 2).coerceAtMost(data.size / 2 - 1)
                                val real = data[bin * 2].toInt()
                                val imag = data[bin * 2 + 1].toInt()
                                (kotlin.math.sqrt((real * real + imag * imag).toDouble()) / 180.0).toFloat().coerceIn(0.035f, 1f)
                            }
                            scope.launch {
                                next.forEachIndexed { index, value ->
                                    if (index < spectrum.size) spectrum[index] = spectrum[index] * 0.35f + value * 0.65f
                                }
                            }
                        }
                    }, android.media.audiofx.Visualizer.getMaxCaptureRate() / 2, false, true)
                    enabled = true
                }
            }
        } else {
            scope.launch { spectrum.indices.forEach { spectrum[it] = 0.045f } }
        }
        onDispose { runCatching { visualizer?.release() } }
    }
    val activeIsPlaying = active?.url == selectedUrl && isPlaying && player.isPlaying
    val visibleStations = radioChannels.filter { station ->
        val matchesSearch = search.isBlank() || station.name.contains(search, true) || station.category.contains(search, true)
        val category = (station.name + " " + station.tags).lowercase()
        val matchesFilter = when (activeFilter) {
            "Türkçe Pop" -> listOf("turkish pop", "turkce pop", "türkçe pop").any(category::contains)
            "Pop" -> category.contains("pop")
            "Rock" -> category.contains("rock")
            "Jazz" -> listOf("jazz", "caz").any(category::contains)
            "Türkü" -> listOf("turku", "türkü").any(category::contains)
            "Arabesk" -> listOf("arabesk", "arabesque").any(category::contains)
            "Klasik" -> listOf("classical", "classic", "klasik", "opera").any(category::contains)
            "Halk Müziği" -> listOf("folk", "halk", "traditional").any(category::contains)
            "Elektronik" -> listOf("electronic", "electronica", "techno", "trance", "house").any(category::contains)
            "Dans" -> listOf("dance", "disco", "club").any(category::contains)
            "Hip-Hop" -> listOf("hip hop", "hip-hop", "rap").any(category::contains)
            "Dini" -> listOf("religious", "islam", "dini", "quran", "koran").any(category::contains)
            else -> true
        }
        matchesSearch && matchesFilter
    }
    if (showWorldMap) { CountryMapScreen(onBack = { showWorldMap = false }, title = "DÜNYA RADYO HARİTASI", onCountrySelected = { code, name -> worldCountryCode = code; worldCountryName = name; radioRegion = "Dünya"; showWorldMap = false; active = null; activeFilter = "Tümü"; search = "" }); return }
    Column(Modifier.fillMaxSize().background(Navy).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text("RADYO", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)
                Text(if (radioRegion == "Türkiye") "TÜRKİYE • CANLI YAYINLAR" else "DÜNYA • ${worldCountryName.ifBlank { "ÜLKE SEÇ" }}", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = {
                radioLoading = true
                radioStatus = "Radyo istasyonları yenileniyor…"
                scope.launch {
                    val code = if (radioRegion == "Türkiye") "TR" else worldCountryCode
                    val country = if (radioRegion == "Türkiye") "Türkiye" else worldCountryName
                    val found = withContext(Dispatchers.IO) { runCatching { fetchRadioBrowserStations(code, country) }.getOrDefault(emptyList()) }
                    if (found.isNotEmpty()) {
                        radioChannels = found
                        if (radioRegion == "Türkiye") runCatching { java.io.File(context.filesDir, "radyo.m3u").writeText(serializeM3u(found), Charsets.UTF_8) }
                        radioStatus = "${found.size} radyo istasyonu güncellendi"
                    } else radioStatus = "Dizin yanıt vermedi; mevcut listen korundu."
                    radioLoading = false
                }
            }, enabled = !radioLoading) { Text(if (radioLoading) "…" else "Yenile", color = Orange, fontSize = 11.sp) }
            TextButton(onClick = { radioPicker.launch(arrayOf("audio/x-mpegurl", "application/x-mpegURL", "text/plain", "*/*")) }) {
                Text("M3U", color = Orange, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Türkiye", "Dünya").forEach { region ->
                FilterChip(selected = radioRegion == region, onClick = { radioRegion = region; activeFilter = "Tümü"; search = ""; active = null; if (region == "Dünya" && worldCountryCode.isBlank()) showWorldMap = true }, label = { Text(if (region == "Türkiye") "🇹🇷 Türkiye Kanalları" else "🌍 Dünya Kanalları", fontSize = 11.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF33415C), selectedLabelColor = Orange))
            }
            if (radioRegion == "Dünya" && worldCountryCode.isNotBlank()) TextButton(onClick = { showWorldMap = true }) { Text("ÜLKE DEĞİŞTİR", color = Orange, fontSize = 9.sp) }
        }
        Spacer(Modifier.height(7.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel)
                .border(1.dp, Color(0xFF31435A), RoundedCornerShape(18.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!active?.logo.isNullOrBlank()) {
                AsyncImage(model = active?.logo, contentDescription = active?.name, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(13.dp)))
            } else {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF24364B)), contentAlignment = Alignment.Center) {
                    Text("♫", color = Orange, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(active?.name ?: "Bir istasyon seçin", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(active?.category ?: if (radioRegion == "Türkiye") "Türkiye radyo istasyonları" else "${worldCountryName.ifBlank { "Dünya" }} radyo istasyonları", color = Muted, fontSize = 11.sp, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(if (activeIsPlaying) Color(0xFF20D9A2) else Muted))
                    Text(if (activeIsPlaying) "CANLI YAYIN" else "OYNATMAYA HAZIR", color = if (activeIsPlaying) Color(0xFF20D9A2) else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (activeIsPlaying) player.pause()
                        else active?.let(onPlay)
                    }, enabled = active != null, modifier = Modifier.size(36.dp)) {
                        Icon(if (activeIsPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (activeIsPlaying) "Duraklat" else "Oynat", tint = Orange)
                    }
                    TextButton(onClick = { if (active?.url == selectedUrl) player.stop() }, enabled = active?.url == selectedUrl, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) {
                        Text("DURDUR", color = Muted, fontSize = 9.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0D1728))
            .border(1.dp, Color(0xFF263B55), RoundedCornerShape(16.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SES GÖRSELLEŞTİRİCİ", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (!permissionGranted) TextButton(onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }, contentPadding = PaddingValues(0.dp)) {
                    Text("Etkinleştir", color = Orange, fontSize = 9.sp)
                }
            }
            RadioVisualizer(spectrum.toList(), visualizerStyle)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("Neon", "Dalga", "Halka", "Parçacık", "Ayna", "Orbit").forEachIndexed { index, label ->
                    FilterChip(
                        selected = visualizerStyle == index,
                        onClick = { visualizerStyle = index; prefs.edit().putInt("radio_visualizer_style", index).apply() },
                        label = { Text(label, fontSize = 9.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF33415C), selectedLabelColor = Orange)
                    )
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        OutlinedTextField(
            value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth().height(48.dp),
            singleLine = true, placeholder = { Text("Radyo, tür veya ülke ara…", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
            trailingIcon = { IconButton(onClick = { startRadioVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli radyo arama", tint = Orange) } },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Orange, unfocusedBorderColor = Color(0xFF31435A),
                cursorColor = Orange, focusedPlaceholderColor = Muted, unfocusedPlaceholderColor = Muted
            )
        )
        Spacer(Modifier.height(5.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 2.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            items(filters) { filter ->
                FilterChip(
                    selected = activeFilter == filter, onClick = { activeFilter = filter },
                    label = { Text(filter, fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF33415C), selectedLabelColor = Orange)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${if (radioRegion == "Türkiye") "TÜRKİYE" else worldCountryName.ifBlank { "DÜNYA" }} İSTASYONLARI • ${visibleStations.size}", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (radioLoading) CircularProgressIndicator(Modifier.size(15.dp), color = Orange, strokeWidth = 2.dp)
        }
        Text(when { radioLoading -> "${if (radioRegion == "Türkiye") "Türkiye" else worldCountryName.ifBlank { "Dünya" }} radyo listesi güncelleniyor…"; radioChannels.isNotEmpty() -> "${radioChannels.size} istasyon yüklendi • ${visibleStations.size} gösteriliyor"; else -> radioStatus }, color = Muted, fontSize = 10.sp, maxLines = 1)
        if (visibleStations.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(if (radioLoading) "İstasyonlar yükleniyor…" else "Aramana uygun istasyon bulunamadı.", color = Muted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 10.dp)) {
                item { ChannelListHeader() }
                items(visibleStations, key = { it.url }) { station ->
                    ChannelRow(station, station.url == selectedUrl, Modifier.fillMaxWidth(), { active = station; onPlay(station) })
                }
            }
        }
    }
}
