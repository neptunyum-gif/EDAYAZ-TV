package com.edayaz.tv

import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (4 or 1024 or 4096 or 512 or 2)
        setContent { EdayazTvApp() }
    }
}

@Composable
fun EdayazTvApp() {
    val context = LocalContext.current
    var streamUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Yayın adresini girerek başlayın") }
    var isPlaying by remember { mutableStateOf(false) }
    val player = remember { ExoPlayer.Builder(context).build() }
    val exoPlayer = player
    DisposableEffect(player) { onDispose { player.release() } }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF22D3EE), background = Color(0xFF080D18), surface = Color(0xFF111827))) {
        Column(Modifier.fillMaxSize().background(Color(0xFF080D18)).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("EDAYAZ", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
                Text(" TV", color = Color(0xFF22D3EE), fontSize = 27.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.weight(1f))
                Text("GESTURE EDITION", color = Color(0xFF94A3B8), fontSize = 11.sp)
            }
            Spacer(Modifier.height(14.dp))
            AndroidView(factory = { ctx -> PlayerView(ctx).also { view -> view.setPlayer(exoPlayer); view.useController = true; view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) } }, modifier = Modifier.weight(1f).fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(status, color = Color(0xFF94A3B8), fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = streamUrl, onValueChange = { streamUrl = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("M3U8 / MP4 yayın bağlantısı") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Color(0xFF22D3EE)))
                Button(onClick = {
                    val url = streamUrl.trim()
                    if (url.startsWith("https://") || url.startsWith("http://")) {
                        player.setMediaItem(MediaItem.fromUri(url)); player.prepare(); player.playWhenReady = true
                        isPlaying = true; status = "Yayın yükleniyor…"
                    } else status = "Geçerli bir http:// veya https:// adresi girin."
                }, shape = RoundedCornerShape(12.dp)) { Text("OYNAT") }
                OutlinedButton(onClick = { player.pause(); isPlaying = false; status = "Oynatma duraklatıldı" }) { Text("DURAKLAT") }
            }
            Spacer(Modifier.height(4.dp))
            Text("HLS • M3U8 • MP4     |     Dokunmatik ve uzaktan kumanda uyumlu oynatıcı", color = Color(0xFF64748B), fontSize = 10.sp)
        }
    }
}
