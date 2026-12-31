package com.edayaz.tv

import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URL
import java.net.HttpURLConnection
import java.text.Normalizer
import java.util.Locale

private data class MapCountry(val name: String, val code: String, val flag: String)

private fun downloadCountryData(url: String): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15000
    c.readTimeout = 25000
    c.setRequestProperty("User-Agent", "EDAYAZ-TV/1.0")
    return try { c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() } } finally { c.disconnect() }
}

private fun normalizedMapName(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT).replace("&", "and").replace(Regex("[^a-z0-9]+"), " ").trim()

private class MapCountryBridge(private val callback: (String) -> Unit) {
    @JavascriptInterface fun select(name: String) {
        Handler(Looper.getMainLooper()).post { callback(name) }
    }
}

@Composable
fun CountryMapScreen(onBack: () -> Unit, onCountrySelected: (String, String) -> Unit, title: String = "DÜNYA TV HARİTASI") {
    val navy = Color(0xFF080D18)
    val panel = Color(0xFF111B2D)
    val orange = Color(0xFFFF8A24)
    val muted = Color(0xFF9AA8BC)
    var countries by remember { mutableStateOf<List<MapCountry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var mapError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val data = JSONArray(downloadCountryData("https://iptv-org.github.io/api/countries.json"))
                (0 until data.length()).mapNotNull { index ->
                    val item = data.optJSONObject(index) ?: return@mapNotNull null
                    val code = item.optString("code")
                    if (code.length != 2) null else MapCountry(item.optString("name"), code, item.optString("flag"))
                }.sortedBy { it.name }
            }
        }
        result.onSuccess { countries = it }.onFailure { mapError = true }
        loading = false
    }

    val latestCountriesState = rememberUpdatedState(countries)
    val filtered = countries.filter { it.name.contains(query, true) || it.code.contains(query, true) }
    Column(Modifier.fillMaxSize().background(navy).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                Text("Haritadan veya ülke listesinden seçim yap", color = muted, fontSize = 10.sp)
            }
            if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = orange, strokeWidth = 2.dp)
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    setBackgroundColor(android.graphics.Color.rgb(8, 13, 24))
                    addJavascriptInterface(MapCountryBridge { mapName ->
                        val key = normalizedMapName(mapName)
                        val aliases = mapOf(
                            "turkey" to "TR", "turkiye" to "TR", "united states of america" to "US",
                            "russia" to "RU", "iran" to "IR", "south korea" to "KR", "north korea" to "KP",
                            "syria" to "SY", "laos" to "LA", "moldova" to "MD", "bolivia" to "BO",
                            "tanzania" to "TZ", "venezuela" to "VE", "brunei" to "BN",
                            "democratic republic of the congo" to "CD"
                        )
                        val found = latestCountriesState.value.firstOrNull { normalizedMapName(it.name) == key }
                        val code = found?.code ?: aliases[key]
                        if (code != null) onCountrySelected(code, found?.name ?: mapName)
                    }, "AndroidCountry")
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL("https://iptv-org.github.io/", WORLD_COUNTRY_MAP_HTML, "text/html", "UTF-8", null)
                }
            },
            update = { },
            modifier = Modifier.fillMaxWidth().height(245.dp).clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF34445A), RoundedCornerShape(14.dp))
        )
        if (mapError) Text("Ülke verisi alınamadı. İnternet bağlantısını kontrol et.", color = Color(0xFFFFB45C), fontSize = 11.sp)
        Text("ÜLKE ARA", color = muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, placeholder = { Text("Ülke adı veya kodu") },
            trailingIcon = { Icon(Icons.Default.Search, null, tint = orange) }
        )
        Text(filtered.size.toString() + " ülke • Güncel ülke listesi", color = muted, fontSize = 10.sp,
            modifier = Modifier.padding(vertical = 7.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2), modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(filtered, key = { it.code }) { country ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(panel)
                        .border(1.dp, Color(0xFF2B3A50), RoundedCornerShape(10.dp))
                        .clickable { onCountrySelected(country.code, country.name) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(country.flag.ifBlank { "🌐" }, fontSize = 18.sp)
                    Spacer(Modifier.width(7.dp))
                    Text(country.name, color = Color.White, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

private val WORLD_COUNTRY_MAP_HTML = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<style>html,body{margin:0;background:#080d18;color:#fff;font-family:Arial;overflow:hidden}#map{width:100%;height:245px}svg{width:100%;height:100%}.country{fill:#24364d;stroke:#71839b;stroke-width:.45;cursor:pointer}.country:active,.country:hover{fill:#ff8a24}.hint{position:absolute;bottom:5px;left:0;right:0;text-align:center;color:#a8b7ca;font-size:10px;pointer-events:none}</style>
<script src="https://cdnjs.cloudflare.com/ajax/libs/d3/7.9.0/d3.min.js"></script><script src="https://cdnjs.cloudflare.com/ajax/libs/topojson/3.0.2/topojson.min.js"></script></head>
<body><div id="map"></div><div class="hint" id="hint">Dünya haritası yükleniyor…</div>
<script>
(async function(){try{
const world=await fetch('https://cdn.jsdelivr.net/npm/world-atlas@2/countries-110m.json').then(r=>r.json());
const features=topojson.feature(world,world.objects.countries).features;
const w=900,h=430,svg=d3.select('#map').append('svg').attr('viewBox','0 0 '+w+' '+h).attr('preserveAspectRatio','xMidYMid meet');
const projection=d3.geoNaturalEarth1().fitSize([w-12,h-12],{type:'FeatureCollection',features});
const path=d3.geoPath(projection);
const layer=svg.append('g');
layer.selectAll('path').data(features).enter().append('path').attr('class','country').attr('d',path)
.on('click',(event,d)=>{const name=d.properties&&d.properties.name;if(name&&window.AndroidCountry)window.AndroidCountry.select(name);document.getElementById('hint').textContent=name||'Ülke';});
const labels=layer.selectAll('text').data(features).enter().append('text')
.attr('x',d=>path.centroid(d)[0]).attr('y',d=>path.centroid(d)[1])
.attr('text-anchor','middle').attr('fill','#fff').attr('stroke','#080d18').attr('stroke-width',2)
.attr('paint-order','stroke').style('pointer-events','none').style('display','none')
.text(d=>d.properties&&d.properties.name||'');
svg.call(d3.zoom().scaleExtent([1,8]).on('zoom',event=>{
layer.attr('transform',event.transform);
labels.style('display',event.transform.k>1.65?'block':'none')
.style('font-size',Math.max(7,12/event.transform.k)+'px');
}));
document.getElementById('hint').textContent='İki parmakla yakınlaştır • Ülke adına dokun';
}catch(e){document.getElementById('hint').textContent='Harita yüklenemedi • aşağıdaki ülke listesini kullan';}})();
</script></body></html>
""".trimIndent()
