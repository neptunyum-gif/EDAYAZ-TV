package com.edayaz.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal fun TvSettingsScreen(
    initialScale: Int,
    onScaleChange: (Int) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    var scale by remember { mutableIntStateOf(initialScale.coerceIn(0, 5)) }
    val labels = listOf("Orijinal en-boy oranı", "Sığdır", "Doldur (kenarları kırp)", "Esnet", "16:9", "4:3")
    Column(Modifier.fillMaxSize().background(Color(0xFF080D18)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Color.White) }
            Text("TV AYARLARI", color = Color.White, style = MaterialTheme.typography.titleLarge)
        }
        Text("Görüntü ölçeklendirme", color = Color(0xFFFF8A24), style = MaterialTheme.typography.titleMedium)
        labels.forEachIndexed { index, label ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                RadioButton(selected = scale == index, onClick = { scale = index; onScaleChange(index) })
                Text(label, color = Color.White)
            }
        }
        Text("Yön: telefonun mevcut dikey/yatay konumuna göre otomatik. Yatay görünüm tam ekran açılır; dikey tam ekran telefonu zorla döndürmez.", color = Color.LightGray)
        Spacer(Modifier.weight(1f))
        Button(onClick = onSave, modifier = Modifier.fillMaxWidth()) { Text("Ayarları kaydet") }
    }
}
