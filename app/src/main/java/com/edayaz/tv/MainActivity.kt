package com.edayaz.tv

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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

private data class TvChannel(val number: Int, val name: String, val category: String)

private val channels = listOf(
    TvChannel(1, "Kanal 1", "GENEL"),
    TvChannel(2, "Kanal 2", "HABER"),
    TvChannel(3, "Kanal 3", "SPOR"),
    TvChannel(4, "Kanal 4", "SİNEMA"),
    TvChannel(5, "Kanal 5", "BELGESEL"),
    TvChannel(6, "Kanal 6", "MÜZİK"),
    TvChannel(7, "Kanal 7", "ÇOCUK"),
    TvChannel(8, "Kanal 8", "EĞLENCE")
)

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
    var selectedChannel by remember { mutableIntStateOf(0) }
    var streamUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Bir kanal seçin veya yayın adresi girin") }
    var playing by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf("") }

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

    fun playCurrent() {
        val url = streamUrl.trim()
        if (!(url.startsWith("https://", true) || url.startsWith("http://", true))) {
            status = "Geçerli bir http:// veya https:// yayın adresi girin"
            return
        }
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
        status = "Yayın yükleniyor…"
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan,
        background = Navy,
        surface = Panel,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().background(Navy).padding(12.dp)
        ) {
            val landscapeLayout = maxWidth > maxHeight
            Column(Modifier.fillMaxSize()) {
                Header()
                Spacer(Modifier.height(10.dp))
                if (landscapeLayout) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1.7f).fillMaxHeight()) {
                            PlayerPanel(player, Modifier.weight(1f).fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            PlayerControls(
                                playing = playing,
                                status = status,
                                streamUrl = streamUrl,
                                onUrlChange = { streamUrl = it },
                                onPlay = { playCurrent() },
                                onPause = { player.pause(); status = "Duraklatıldı" },
                                onStop = { player.stop(); playing = false; status = "Yayın durduruldu" }
                            )
                        }
                        ChannelPanel(
                            modifier = Modifier.weight(0.85f).fillMaxHeight(),
                            selected = selectedChannel,
                            onSelect = { selectedChannel = it; status = "${channels[it].name} seçildi • yayın adresini girin" }
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        PlayerPanel(player, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        Spacer(Modifier.height(8.dp))
                        PlayerControls(
                            playing = playing,
                            status = status,
                            streamUrl = streamUrl,
                            onUrlChange = { streamUrl = it },
                            onPlay = { playCurrent() },
                            onPause = { player.pause(); status = "Duraklatıldı" },
                            onStop = { player.stop(); playing = false; status = "Yayın durduruldu" }
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("KANALLAR", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Spacer(Modifier.height(6.dp))
                        ChannelPanel(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            selected = selectedChannel,
                            onSelect = { selectedChannel = it; status = "${channels[it].name} seçildi • yayın adresini girin" },
                            horizontal = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("EDAYAZ", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
        Text(" TV", color = Cyan, fontSize = 24.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.weight(1f))
        Text("LIVE PLAYER", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
    }
}

@Composable
private fun PlayerPanel(player: ExoPlayer, modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black)
            .border(1.dp, Color(0xFF24334A), RoundedCornerShape(14.dp))
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xCCB91C1C)).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text("●  EDAYAZ TV", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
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
    onStop: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(status, color = if (playing) Cyan else Muted, fontSize = 11.sp, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = streamUrl,
                onValueChange = onUrlChange,
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("M3U8 / MP4 yayın URL'si", fontSize = 12.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Cyan,
                    unfocusedBorderColor = Color(0xFF334155)
                )
            )
            Button(onClick = onPlay, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), shape = RoundedCornerShape(10.dp)) {
                Text("OYNAT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onPause, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("DURAKLAT", fontSize = 10.sp) }
            OutlinedButton(onClick = onStop, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("DURDUR", fontSize = 10.sp) }
        }
    }
}

@Composable
private fun ChannelPanel(
    modifier: Modifier = Modifier,
    selected: Int,
    onSelect: (Int) -> Unit,
    horizontal: Boolean = false
) {
    if (horizontal) {
        androidx.compose.foundation.lazy.LazyRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 4.dp)
        ) {
            items(channels) { channel ->
                ChannelCard(channel, selected == channel.number - 1, Modifier.width(116.dp).fillMaxHeight()) {
                    onSelect(channel.number - 1)
                }
            }
        }
    } else {
        LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            item {
                Text("KANAL LİSTESİ", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(4.dp))
            }
            items(channels) { channel ->
                ChannelCard(channel, selected == channel.number - 1, Modifier.fillMaxWidth()) {
                    onSelect(channel.number - 1)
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
        Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) Cyan else Color(0xFF26364D)), contentAlignment = Alignment.Center) {
            Text(channel.number.toString().padStart(2, '0'), color = if (selected) Navy else Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(channel.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(channel.category, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
        }
        if (selected) Text("●", color = Cyan, fontSize = 10.sp)
    }
}
