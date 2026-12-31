package com.edayaz.tv

import android.content.Context
import android.graphics.Bitmap
import android.net.wifi.WifiManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.net.URL
import java.util.Locale
import java.util.UUID
import fi.iki.elonen.NanoHTTPD

private class LocalTvBackupServer(
    port: Int,
    private val token: String,
    private val payload: ByteArray
) : NanoHTTPD("0.0.0.0", port) {
    override fun serve(session: IHTTPSession): Response {
        if (session.uri != "/backup" || session.parameters["token"]?.firstOrNull() != token) {
            return newFixedLengthResponse(Response.Status.FORBIDDEN, MIME_PLAINTEXT, "Erişim reddedildi")
        }
        return newFixedLengthResponse(Response.Status.OK, "application/zip", ByteArrayInputStream(payload), payload.size.toLong())
    }
}

@Composable
internal fun TvQrTransferScreen(
    context: Context,
    playlist: String,
    countryPlaylist: String,
    worldPlaylist: String,
    favorites: Set<String>,
    lockedUrls: Set<String>,
    onImport: (TvBackupPayload) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var server by remember { mutableStateOf<LocalTvBackupServer?>(null) }
    var status by remember { mutableStateOf("İki telefon da aynı Wi-Fi ağına bağlı olmalı.") }
    var busy by remember { mutableStateOf(false) }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            scope.launch {
                busy = true
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        val uri = URL(contents)
                        require(uri.protocol == "http" && uri.path == "/backup") { "QR kodu EDAYAZ TV yedeği değil." }
                        val connection = uri.openConnection() as java.net.HttpURLConnection
                        connection.connectTimeout = 10000; connection.readTimeout = 30000
                        try {
                            val bytes = connection.inputStream.use { input ->
                                val out = java.io.ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                var total = 0
                                while (true) {
                                    val n = input.read(buffer); if (n < 0) break
                                    total += n; require(total <= 50 * 1024 * 1024) { "Yedek boyutu sınırı aşıldı." }
                                    out.write(buffer, 0, n)
                                }
                                out.toByteArray()
                            }
                            TvBackupManager.read(ByteArrayInputStream(bytes))
                        } finally { connection.disconnect() }
                    }
                }
                imported.onSuccess { payload -> onImport(payload); status = "Yedek alındı ve mevcut listeye eklendi." }
                    .onFailure { status = "QR aktarımı başarısız: ${it.localizedMessage ?: "bağlantı hatası"}" }
                busy = false
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { runCatching { server?.stop() } }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF080D18)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
            Text("QR İLE CİHAZ AKTARIMI", color = Color.White, style = MaterialTheme.typography.titleLarge)
        }
        Text("Gönderen telefonda QR kod oluşturun. Diğer telefonda QR tara seçeneğini kullanın. İki cihaz aynı Wi-Fi ağında olmalı; mobil veri kullanılmaz.", color = Color.LightGray, fontSize = 12.sp)
        Button(onClick = {
            runCatching {
                server?.stop()
                @Suppress("DEPRECATION")
                val ip = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).connectionInfo.ipAddress
                require(ip != 0) { "Wi-Fi IP adresi alınamadı. Aynı Wi-Fi ağına bağlanın." }
                val host = String.format(Locale.US, "%d.%d.%d.%d", ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)
                val token = UUID.randomUUID().toString()
                val zip = TvBackupManager.create(context, playlist, favorites, lockedUrls, countryPlaylist, worldPlaylist)
                val newServer = LocalTvBackupServer(8765, token, zip)
                newServer.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                server = newServer
                val link = "http://$host:8765/backup?token=$token"
                val matrix = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 760, 760)
                qrBitmap = Bitmap.createBitmap(760, 760, Bitmap.Config.ARGB_8888).also { bitmap ->
                    for (y in 0 until 760) for (x in 0 until 760) {
                        bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                    }
                }
                status = "QR hazır. Alıcı telefondan okutun; aktarım geçici token korumalı bağlantıyla yapılır."
            }.onFailure { status = "QR oluşturulamadı: ${it.localizedMessage}" }
        }, modifier = Modifier.fillMaxWidth()) { Text("Bu telefonu gönderen yap • QR oluştur") }
        qrBitmap?.let { Image(it.asImageBitmap(), "Yedek aktarım QR kodu", modifier = Modifier.fillMaxWidth().weight(1f).padding(12.dp)) }
        OutlinedButton(onClick = {
            val options = ScanOptions().apply {
                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                setPrompt("Gönderen telefondaki EDAYAZ TV QR kodunu okutun")
                setBeepEnabled(false)
                setOrientationLocked(false)
            }
            scanner.launch(options)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Yedek alınıyor…" else "QR tara • Bu telefona yedek al") }
        Text(status, color = Color(0xFFFFB45D), fontSize = 12.sp)
    }
}
