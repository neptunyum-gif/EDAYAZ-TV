package com.edayaz.tv

import android.os.Bundle
import android.util.Base64
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF111B2D)
private val Cyan = Color(0xFF22D3EE)
private val Muted = Color(0xFF94A3B8)

private data class TvChannel(
    val number: Int,
    val name: String,
    val category: String,
    val url: String,
    val logo: String? = null
)

private fun parseM3u(text: String): List<TvChannel> {
    val result = mutableListOf<TvChannel>()
    var name = ""
    var group = "GENEL"
    var logo: String? = null
    text.lineSequence().forEach { raw ->
        val line = raw.trim().removePrefix("\uFEFF")
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                val attrs = Regex("""([\w-]+)="([^"]*)""").findAll(line)
                    .associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                name = attrs["tvg-name"]?.takeIf { it.isNotBlank() }
                    ?: line.substringAfterLast(',').trim().ifBlank { "Kanal ${result.size + 1}" }
                group = attrs["group-title"]?.ifBlank { "GENEL" } ?: "GENEL"
                logo = attrs["tvg-logo"]
                if (name.isBlank()) name = "Kanal ${result.size + 1}"
            }
            line.startsWith("#EXTGRP:", ignoreCase = true) -> group = line.substringAfter(':').trim().ifBlank { "GENEL" }
            line.startsWith("#") || line.isBlank() -> Unit
            line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                val channelName = name.ifBlank { "Kanal ${result.size + 1}" }
                result += TvChannel(result.size + 1, channelName, group, line, logo)
                name = ""
                group = "GENEL"
                logo = null
            }
        }
    }
    return result
}

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { EdayazTvApp() }
    }
}

@Composable
private fun EdayazTvApp() {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var selectedChannel by remember { mutableIntStateOf(-1) }
    var streamUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("M3U / M3U8 listenizi yükleyin veya yayın adresi girin") }
    var playing by remember { mutableStateOf(false) }
    var playlistName by remember { mutableStateOf("") }

    // APK içine gömülü varsayılan liste: uygulama ilk açılışta kanalları otomatik yükler.
    LaunchedEffect(Unit) {
        runCatching {
            context.assets.open("edayaz-birlesik.m3u.gz.b64").bufferedReader(Charsets.UTF_8).use { reader ->
                val encoded = reader.readText().substringAfter("\\n").trim()
                GZIPInputStream(ByteArrayInputStream(Base64.decode(encoded, Base64.DEFAULT)))
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
            }
        }.onSuccess { bundled ->
            val preloaded = parseM3u(bundled)
            if (preloaded.isNotEmpty()) {
                channels = preloaded
                selectedChannel = 0
                playlistName = "EDAYAZ Birleşik Liste"
                streamUrl = preloaded.first().url
                status = "${preloaded.size} kanal hazır • EDAYAZ Birleşik Liste"
            } else {
                status = "Dahili kanal listesi boş veya okunamadı"
            }
        }.onFailure {
            status = "Dahili kanal listesi bulunamadı: ${it.localizedMessage ?: "dosya hatası"}"
        }
    }

    fun playUrl(urlValue: String) {
        val url = urlValue.trim()
        if (!(url.startsWith("https://", true) || url.startsWith("http://", true))) {
            status = "Geçerli bir http:// veya https:// yayın adresi girin"
            return
        }
        streamUrl = url
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
        status = "Yayın yükleniyor…"
    }

    val playlistPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }
            try {
                val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Dosya okunamadı")
                val imported = parseM3u(content)
                if (imported.isEmpty()) {
                    status = "Listede oynatılabilir kanal bulunamadı. M3U dosyasını kontrol edin."
                } else {
                    channels = imported
                    selectedChannel = 0
                    playlistName = uri.lastPathSegment?.substringAfterLast('/') ?: "M3U listesi"
                    status = "${imported.size} kanal yüklendi • ${playlistName}"
                    streamUrl = imported.first().url
                }
            } catch (e: Exception) {
                status = "M3U dosyası okunamadı: ${e.localizedMessage ?: "bilinmeyen hata"}"
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (isPlaying) status = "CANLI YAYIN"
            }
            override fun onPlayerError(error: PlaybackException) {
                playing = false
                status = "Yayın açılamadı: bağlantıyı veya adresi kontrol edin"
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_BUFFERING) status = "Yayın yükleniyor…"
                if (playbackState == Player.STATE_ENDED) status = "Yayın sona erdi"
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    fun selectChannel(channel: TvChannel) {
        selectedChannel = channel.number - 1
        playUrl(channel.url)
        status = "${channel.name} • yayın yükleniyor…"
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan, background = Navy, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Navy).padding(12.dp)) {
            val landscapeLayout = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                Header(
                    playlistName = playlistName,
                    channelCount = channels.size,
                    onLoadPlaylist = {
                        playlistPicker.launch(arrayOf("*/*"))
                    }
                )
                Spacer(Modifier.height(10.dp))
                if (landscapeLayout) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1.7f).fillMaxHeight()) {
                            PlayerPanel(player, Modifier.weight(1f).fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            PlayerControls(
                                playing, status, streamUrl,
                                onUrlChange = { streamUrl = it },
                                onPlay = { playUrl(streamUrl) },
                                onPause = { player.pause(); status = "Duraklatıldı" },
                                onStop = { player.stop(); playing = false; status = "Yayın durduruldu" },
                                onLoadPlaylist = { playlistPicker.launch(arrayOf("*/*")) }
                            )
                        }
                        ChannelPanel(
                            modifier = Modifier.weight(0.85f).fillMaxHeight(),
                            channels = channels,
                            selected = selectedChannel,
                            onSelect = { selectChannel(it) }
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        PlayerPanel(player, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        Spacer(Modifier.height(8.dp))
                        PlayerControls(
                            playing, status, streamUrl,
                            onUrlChange = { streamUrl = it },
                            onPlay = { playUrl(streamUrl) },
                            onPause = { player.pause(); status = "Duraklatıldı" },
                            onStop = { player.stop(); playing = false; status = "Yayın durduruldu" },
                            onLoadPlaylist = { playlistPicker.launch(arrayOf("*/*")) }
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("KANALLAR  •  ${channels.size}", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(6.dp))
                        ChannelPanel(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            channels = channels,
                            selected = selectedChannel,
                            onSelect = { selectChannel(it) },
                            horizontal = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(playlistName: String, channelCount: Int, onLoadPlaylist: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("EDAYAZ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                Text(" TV", color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
            Text(if (channelCount > 0) "${playlistName} • ${channelCount} kanal" else "M3U / M3U8 OYNATICI", color = Muted, fontSize = 9.sp, maxLines = 1)
        }
        Button(onClick = onLoadPlaylist, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), shape = RoundedCornerShape(9.dp)) {
            Text("＋ LİSTE YÜKLE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PlayerPanel(player: ExoPlayer, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black)
        .border(1.dp, Color(0xFF24334A), RoundedCornerShape(14.dp))) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    setPlayer(player)
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            },
            update = { it.setPlayer(player) },
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(5.dp))
            .background(Color(0xCCB91C1C)).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text("● EDAYAZ TV", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PlayerControls(
    playing: Boolean,
    status: String,
    streamUrl: String,
    onUrlChange: (String) -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onLoadPlaylist: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(status, color = if (playing) Cyan else Muted, fontSize = 11.sp, maxLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = streamUrl, onValueChange = onUrlChange,
                modifier = Modifier.weight(1f), singleLine = true,
                placeholder = { Text("M3U8 / MP4 yayın URL'si", fontSize = 12.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Cyan, unfocusedBorderColor = Color(0xFF334155)
                )
            )
            Button(onClick = onPlay, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp), shape = RoundedCornerShape(10.dp)) {
                Text("OYNAT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onLoadPlaylist, modifier = Modifier.weight(1.25f), contentPadding = PaddingValues(4.dp)) { Text("M3U AÇ", fontSize = 10.sp) }
            OutlinedButton(onClick = onPause, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("DURAKLAT", fontSize = 10.sp) }
            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("DURDUR", fontSize = 10.sp) }
        }
    }
}

@Composable
private fun ChannelPanel(
    modifier: Modifier = Modifier,
    channels: List<TvChannel>,
    selected: Int,
    onSelect: (TvChannel) -> Unit,
    horizontal: Boolean = false
) {
    if (horizontal) {
        androidx.compose.foundation.lazy.LazyRow(
            modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 4.dp)
        ) {
            items(channels) { channel ->
                ChannelCard(channel, selected == channel.number - 1, Modifier.width(128.dp).fillMaxHeight()) { onSelect(channel) }
            }
        }
    } else {
        LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            item {
                Text("KANAL LİSTESİ", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(4.dp))
            }
            items(channels) { channel ->
                ChannelCard(channel, selected == channel.number - 1, Modifier.fillMaxWidth()) { onSelect(channel) }
            }
            if (channels.isEmpty()) {
                item {
                    Text("Henüz kanal yok. Üstteki LİSTE YÜKLE düğmesinden .m3u veya .m3u8 dosyası seçin.",
                        color = Muted, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ChannelCard(channel: TvChannel, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF123447) else Panel)
            .border(1.dp, if (selected) Cyan else Color(0xFF24334A), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
            .background(if (selected) Cyan else Color(0xFF26364D)), contentAlignment = Alignment.Center) {
            Text(channel.number.toString().padStart(2, '0'), color = if (selected) Navy else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(channel.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(channel.category, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp, maxLines = 1)
        }
        if (selected) Text("●", color = Cyan, fontSize = 10.sp)
    }
}
