package com.edayaz.tv

import android.Manifest
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.content.res.Configuration
import android.app.PictureInPictureParams
import android.util.Rational
import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import android.view.View
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URL
import java.net.HttpURLConnection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.math.hypot
import kotlin.math.abs

private val Navy = Color(0xFF080D18)
private val Panel = Color(0xFF111B2D)
private val Orange = Color(0xFFFF8A24)
private val Muted = Color(0xFF9AA8BC)

class EdayazCastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder().setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID).build()
    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

private data class TvChannel(val number: Int, val name: String, val category: String, val url: String, val logo: String? = null, val tvgId: String? = null)
private data class TvProgram(val channelUrl: String, val title: String, val start: Long, val end: Long, val description: String = "")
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
    var tvgId: String? = null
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
                tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() }
            }
            line.startsWith("#EXTGRP:", true) -> group = line.substringAfter(':').trim().ifBlank { "GENEL" }
            line.isBlank() || line.startsWith("#") -> Unit
            line.startsWith("http://", true) || line.startsWith("https://", true) -> {
                val safeUrl = runCatching { URI(line).takeIf { it.scheme in listOf("http", "https") && it.host != null }?.toASCIIString() }.getOrNull()
                if (safeUrl != null && safeUrl.length <= 8192) {
                    result += TvChannel(result.size + 1, name.ifBlank { "Kanal ${result.size + 1}" }, group, safeUrl, logo, tvgId)
                }
                name = ""; group = "GENEL"; logo = null; tvgId = null
            }
        }
    }
    return result
}


private fun normalizeEpgName(value: String): String =
    value.lowercase(Locale.ROOT).replace("ı", "i").filter { it.isLetterOrDigit() }

private fun parseXmltv(input: java.io.InputStream, compressed: Boolean, channels: List<TvChannel>): List<TvProgram> {
    val source = if (compressed) GZIPInputStream(input) else input
    val parser = Xml.newPullParser()
    parser.setInput(source, "UTF-8")
    val now = System.currentTimeMillis()
    val horizon = now + 36L * 60L * 60L * 1000L
    val byId = mutableMapOf<String, TvChannel>()
    channels.forEach { channel -> channel.tvgId?.let { byId[it.lowercase(Locale.ROOT)] = channel } }
    val byName = channels.associateBy { normalizeEpgName(it.name) }
    val matchedIds = mutableMapOf<String, TvChannel>()
    val result = mutableListOf<TvProgram>()
    var currentChannelId = ""
    var currentProgrammeId = ""
    var currentStart = ""
    var currentStop = ""
    var title = ""
    var description = ""
    var inChannel = false
    var inProgramme = false

    fun parseXmltvTime(raw: String): Long? {
        val value = raw.trim()
        val formats = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmss")
        for (pattern in formats) {
            val dateParser = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
            runCatching { dateParser.parse(value)?.time }.getOrNull()?.let { return it }
        }
        return null
    }

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT && result.size < 6000) {
        when (event) {
            XmlPullParser.START_TAG -> when (parser.name) {
                "channel" -> {
                    inChannel = true
                    currentChannelId = parser.getAttributeValue(null, "id").orEmpty()
                }
                "programme" -> {
                    inProgramme = true
                    currentProgrammeId = parser.getAttributeValue(null, "channel").orEmpty()
                    currentStart = parser.getAttributeValue(null, "start").orEmpty()
                    currentStop = parser.getAttributeValue(null, "stop").orEmpty()
                    title = ""
                    description = ""
                }
                "display-name" -> if (inChannel) {
                    val displayName = runCatching { parser.nextText() }.getOrDefault("")
                    byName[normalizeEpgName(displayName)]?.let { matchedIds[currentChannelId] = it }
                }
                "title" -> if (inProgramme && title.isBlank()) title = runCatching { parser.nextText() }.getOrDefault("")
                "desc" -> if (inProgramme && description.isBlank()) description = runCatching { parser.nextText() }.getOrDefault("")
            }
            XmlPullParser.END_TAG -> when (parser.name) {
                "channel" -> inChannel = false
                "programme" -> {
                    val channel = byId[currentProgrammeId.lowercase(Locale.ROOT)] ?: matchedIds[currentProgrammeId]
                    val start = parseXmltvTime(currentStart)
                    val end = parseXmltvTime(currentStop)
                    if (channel != null && start != null && end != null && end > now && start < horizon && title.isNotBlank()) {
                        result.add(TvProgram(channel.url, title.trim(), start, end, description.trim()))
                    }
                    inProgramme = false
                }
            }
        }
        event = parser.next()
    }
    source.close()
    return result.sortedBy { it.start }
}

private fun isChildSafe(channel: TvChannel): Boolean {
    val text = (channel.name + " " + channel.category).lowercase(Locale.ROOT)
    val blocked = listOf("adult", "xxx", "porn", "erotic", "erotica", "18+", "+18", "sex", "nude")
    return blocked.none { text.contains(it) }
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

class MainActivity : ComponentActivity() {
    private var playbackActive = false
    private var pipMode by mutableStateOf(false)

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && playbackActive) {
            runCatching {
                val params = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Persist the first fatal exception so it can be read on the next launch.
        val crashFile = java.io.File(filesDir, "edayaz_startup_crash.txt")
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashFile.writeText(
                    "EDAYAZ TV STARTUP CRASH\\n" +
                    "Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\\n" +
                    "Device: ${Build.MANUFACTURER} ${Build.MODEL}\\n\\n" +
                    android.util.Log.getStackTraceString(error)
                )
            }
            previousHandler?.uncaughtException(thread, error)
        }

        if (crashFile.exists()) {
            val root = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(24, 24, 24, 24)
                setBackgroundColor(android.graphics.Color.rgb(8, 13, 24))
            }
            val heading = android.widget.TextView(this).apply {
                text = "EDAYAZ TV – HATA RAPORU"
                textSize = 20f
                setTextColor(android.graphics.Color.WHITE)
            }
            val details = android.widget.TextView(this).apply {
                text = runCatching { crashFile.readText() }.getOrDefault("Hata raporu okunamadı.")
                textSize = 12f
                setTextColor(android.graphics.Color.LTGRAY)
                setTextIsSelectable(true)
                setPadding(0, 18, 0, 18)
            }
            val scroll = android.widget.ScrollView(this).apply {
                addView(details)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                )
            }
            val copy = android.widget.Button(this).apply {
                text = "Hata raporunu kopyala"
                setOnClickListener {
                    val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("EDAYAZ TV crash", details.text))
                    android.widget.Toast.makeText(this@MainActivity, "Hata raporu kopyalandı. Sohbete yapıştırabilirsin.", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            val clear = android.widget.Button(this).apply {
                text = "Raporu sil ve yeniden dene"
                setOnClickListener {
                    crashFile.delete()
                    recreate()
                }
            }
            root.addView(heading)
            root.addView(scroll)
            root.addView(copy)
            root.addView(clear)
            setContentView(root)
            return
        }

        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching { CastContext.getSharedInstance(this) }
        setContent { EdayazTvApp(isInPip = pipMode, onPlaybackState = { playbackActive = it }) }
    }
}

@Composable
private fun EdayazTvApp(isInPip: Boolean = false, onPlaybackState: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val player = remember(context) { ExoPlayer.Builder(context.applicationContext).build() }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) { onPlaybackState(isPlayingNow) }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); onPlaybackState(false); player.release() }
    }
    var channels by remember { mutableStateOf<List<TvChannel>>(emptyList()) }
    var selected by remember { mutableIntStateOf(-1) }
    var streamUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Kanallar hazırlanıyor…") }
    var isPlaying by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var playerResizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playlistName by remember { mutableStateOf("EDAYAZ Birleşik Liste") }
    var fullScreen by remember { mutableStateOf(false) }
    var overlayList by remember { mutableStateOf(false) }
    var multiView by remember { mutableStateOf(false) }
    var categoryPicker by remember { mutableStateOf(false) }
    var activeCategory by remember { mutableStateOf("") }
    var groupPage by remember { mutableIntStateOf(0) }
    var multiViewCount by remember { mutableIntStateOf(10) }
    var zappingMode by remember { mutableStateOf(false) }
    var zappingIntervalSeconds by remember { mutableIntStateOf(15) }
    var youtubeMode by remember { mutableStateOf(false) }
    var countryMode by remember { mutableStateOf(false) }
    var epgMode by remember { mutableStateOf(false) }
    var epgUrl by remember { mutableStateOf("https://teleonline.github.io/epg/epg.xml.gz") }
    var epgPrograms by remember { mutableStateOf<List<TvProgram>>(emptyList()) }
    var epgLoading by remember { mutableStateOf(false) }
    var epgStatus by remember { mutableStateOf("EPG kaynağı hazır. Rehberi indirmek için Güncelle’ye dokunun.") }
    var channelManagerMode by remember { mutableStateOf(false) }
    var gestureSettingsMode by remember { mutableStateOf(false) }
    var mediaLibraryMode by remember { mutableStateOf(false) }
    var reverseSwipe by remember { mutableStateOf(false) }
    var tapToMute by remember { mutableStateOf(false) }
    var longPressFavorites by remember { mutableStateOf(false) }
    var circleOpensCategories by remember { mutableStateOf(false) }
    var channelHealth by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var alternateStreams by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val scope = rememberCoroutineScope()
    var youtubeQuery by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(setOf<String>()) }
    var profileDataLoaded by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var profiles by remember { mutableStateOf(listOf("Ana Profil")) }
    var activeProfile by remember { mutableStateOf("Ana Profil") }
    var profileMenuExpanded by remember { mutableStateOf(false) }
    var showNewProfileDialog by remember { mutableStateOf(false) }
    var childMode by remember { mutableStateOf(false) }
    var childPin by remember { mutableStateOf("") }
    var showChildPinDialog by remember { mutableStateOf(false) }
    var childPinPurpose by remember { mutableStateOf("setup") }
    var childPinInput by remember { mutableStateOf("") }
    var newProfileName by remember { mutableStateOf("") }
    var voiceQuery by remember { mutableStateOf("") }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) { voiceQuery = spoken.trim(); overlayList = fullScreen; status = "Sesli arama: " + voiceQuery }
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

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("edayaz_user_data", 0)
        val savedProfiles = prefs.getStringSet("profiles", null)?.toList()?.sorted().orEmpty()
        profiles = if (savedProfiles.isEmpty()) listOf("Ana Profil") else savedProfiles
        activeProfile = prefs.getString("active_profile", profiles.first())?.takeIf { it in profiles } ?: profiles.first()
        favorites = prefs.getStringSet("favorites_$activeProfile", mutableSetOf<String>())?.toSet() ?: emptySet()
        profileDataLoaded = true
        childMode = prefs.getBoolean("child_mode_$activeProfile", false)
        childPin = prefs.getString("child_mode_pin", "").orEmpty()
        reverseSwipe = prefs.getBoolean("gesture_reverse_swipe", false)
        tapToMute = prefs.getBoolean("gesture_tap_mute", false)
        longPressFavorites = prefs.getBoolean("gesture_long_favorites", false)
        circleOpensCategories = prefs.getBoolean("gesture_circle_categories", false)
        alternateStreams = prefs.getStringSet("alternate_streams", emptySet())?.mapNotNull { entry ->
            val split = entry.split("\\u001F", limit = 2); if (split.size == 2) split[0] to split[1] else null
        }?.toMap() ?: emptyMap()
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("edayaz-birlesik.m3u.gz.b64").bufferedReader(Charsets.UTF_8).use { it.readText().substringAfter("\\n").trim() }
                    .let { encoded -> GZIPInputStream(ByteArrayInputStream(Base64.decode(encoded, Base64.DEFAULT))).bufferedReader(Charsets.UTF_8).use { it.readText() } }
            }
        }
        loaded.onSuccess { data ->
            val list = runCatching { parseM3u(data) }.getOrDefault(emptyList())
            channels = list
            if (list.isNotEmpty()) { selected = 0; streamUrl = list.first().url; status = "${list.size} kanal hazır" }
            else status = "Dahili kanal listesi boş veya okunamadı"
        }.onFailure { status = "Kanal listesi yüklenemedi: ${it.localizedMessage ?: "dosya hatası"}" }
    }

    fun playChannel(channel: TvChannel) {
        selected = channel.number - 1
        val targetUrl = alternateStreams[channel.url]?.takeIf { it.isNotBlank() } ?: channel.url
        streamUrl = targetUrl
        runCatching {
            player.setMediaItem(MediaItem.fromUri(targetUrl))
            player.prepare()
            player.playWhenReady = true
            status = "${channel.name} yükleniyor…"
        }.onFailure { status = "Yayın başlatılamadı: ${it.localizedMessage ?: "adres hatası"}" }
    }
    fun toggleChannelFavorite(channel: TvChannel) {
        val key = "channel:" + channel.url
        favorites = if (key in favorites) favorites - key else favorites + key
    }
    fun activateProfile(name: String) {
        val prefs = context.getSharedPreferences("edayaz_user_data", 0)
        activeProfile = name
        favorites = prefs.getStringSet("favorites_$name", mutableSetOf<String>())?.toSet() ?: emptySet()
        childMode = prefs.getBoolean("child_mode_$name", false)
        favoritesOnly = false
        prefs.edit().putString("active_profile", name).apply()
    }
    LaunchedEffect(activeProfile, favorites, profileDataLoaded, childMode) {
        if (profileDataLoaded) context.getSharedPreferences("edayaz_user_data", 0).edit()
            .putStringSet("profiles", HashSet(profiles))
            .putString("active_profile", activeProfile)
            .putStringSet("favorites_$activeProfile", HashSet(favorites))
            .putBoolean("child_mode_$activeProfile", childMode)
            .apply()
    }

    fun loadEpg() {
        if (channels.isEmpty()) { epgStatus = "Önce bir kanal listesi yükleyin."; return }
        val sourceUrl = epgUrl.trim()
        if (!sourceUrl.startsWith("https://", true) && !sourceUrl.startsWith("http://", true)) { epgStatus = "Geçerli bir HTTP/HTTPS EPG adresi girin."; return }
        epgLoading = true
        epgStatus = "Program rehberi indiriliyor ve kanallarla eşleştiriliyor…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = (URL(sourceUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20000
                        readTimeout = 90000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "EDAYAZ-TV/1.0")
                    }
                    try {
                        connection.connect()
                        if (connection.responseCode !in 200..299) error("EPG sunucusu HTTP ${connection.responseCode}")
                        connection.inputStream.use { stream -> parseXmltv(stream, sourceUrl.lowercase(Locale.ROOT).endsWith(".gz"), channels) }
                    } finally { connection.disconnect() }
                }
            }
            result.onSuccess { loaded ->
                epgPrograms = loaded
                epgStatus = if (loaded.isEmpty()) "EPG indirildi ancak mevcut kanal listenle eşleşen program bulunamadı. Kanal tvg-id bilgilerini veya başka bir EPG kaynağını kontrol et." else "${loaded.size} program eşleştirildi."
            }.onFailure { epgStatus = "EPG yüklenemedi: ${it.localizedMessage ?: "bağlantı veya XML hatası"}" }
            epgLoading = false
        }
    }

    fun checkChannelHealth(channel: TvChannel) {
        channelHealth = channelHealth + (channel.url to "Kontrol ediliyor…")
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = (URL(channel.url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"; connectTimeout = 5000; readTimeout = 5000; instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "EDAYAZ-TV/1.0")
                    }
                    try {
                        val code = connection.responseCode
                        if (code == 405 || code == 501) {
                            connection.disconnect()
                            val retry = (URL(channel.url).openConnection() as HttpURLConnection).apply {
                                requestMethod = "GET"; connectTimeout = 5000; readTimeout = 5000; instanceFollowRedirects = true
                                setRequestProperty("Range", "bytes=0-0"); setRequestProperty("User-Agent", "EDAYAZ-TV/1.0")
                            }
                            try { retry.responseCode } finally { retry.disconnect() }
                        } else code
                    } finally { connection.disconnect() }
                }
            }
            channelHealth = channelHealth + (channel.url to result.fold(
                onSuccess = { code -> when (code) { in 200..399 -> "Erişilebilir (HTTP $code)"; 401, 403 -> "Erişim kısıtlı (HTTP $code)"; 404, 410 -> "Yayın bulunamadı (HTTP $code)"; else -> "Belirsiz (HTTP $code)" } },
                onFailure = { "Kontrol edilemedi" }
            ))
        }
    }

    fun saveAlternate(channel: TvChannel, value: String) {
        val cleaned = value.trim()
        if (cleaned.isNotEmpty() && !(cleaned.startsWith("http://", true) || cleaned.startsWith("https://", true))) {
            status = "Alternatif adres http:// veya https:// ile başlamalı"; return
        }
        alternateStreams = if (cleaned.isBlank()) alternateStreams - channel.url else alternateStreams + (channel.url to cleaned)
        context.getSharedPreferences("edayaz_user_data", 0).edit()
            .putStringSet("alternate_streams", alternateStreams.map { (key, url) -> key + "\\u001F" + url }.toSet()).apply()
        status = if (cleaned.isBlank()) "Alternatif yayın adresi kaldırıldı" else "Alternatif yayın adresi kaydedildi"
    }

    fun castCurrentChannel() {
        val target = streamUrl.trim()
        if (target.isBlank()) { status = "Önce bir yayın seçin"; return }
        runCatching {
            val session = CastContext.getSharedInstance(context).sessionManager.currentCastSession
                ?: error("Önce Chromecast simgesinden bir cihaz seçin")
            val remote = session.remoteMediaClient ?: error("Chromecast medya bağlantısı hazır değil")
            val contentType = when {
                target.contains(".m3u8", true) -> "application/x-mpegURL"
                target.contains(".mpd", true) -> "application/dash+xml"
                else -> "video/mp4"
            }
            val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_TV_SHOW).apply {
                putString(MediaMetadata.KEY_TITLE, channels.getOrNull(selected)?.name ?: "EDAYAZ TV")
            }
            val info = MediaInfo.Builder(target).setStreamType(MediaInfo.STREAM_TYPE_LIVE)
                .setContentType(contentType).setMetadata(metadata).build()
            remote.load(MediaLoadRequestData.Builder().setMediaInfo(info).build())
        }.onSuccess { status = "Chromecast aktarım isteği gönderildi" }
            .onFailure { status = "Chromecast: ${it.localizedMessage ?: "aktarım başlatılamadı"}" }
    }

    fun playUrl() {
        val u = streamUrl.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) { status = "Geçerli bir http/https yayın adresi girin"; return }
        runCatching { player.setMediaItem(MediaItem.fromUri(u)); player.prepare(); player.playWhenReady = true; status = "Yayın yükleniyor…" }
            .onFailure { status = "Yayın başlatılamadı: ${it.localizedMessage ?: "adres hatası"}" }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Dosya okunamadı")
            }.onSuccess { text ->
                runCatching { parseM3u(text) }.onSuccess { imported ->
                    if (imported.isEmpty()) status = "Listede geçerli kanal bulunamadı"
                    else { channels = imported; selected = 0; playlistName = uri.lastPathSegment?.substringAfterLast('/') ?: "M3U listesi"; status = "${imported.size} kanal yüklendi" }
                }.onFailure { status = "Playlist hatası: ${it.localizedMessage}" }
            }.onFailure { status = "Dosya okunamadı: ${it.localizedMessage}" }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(value: Boolean) { isPlaying = value; if (value) status = "CANLI YAYIN" }
            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                status = "Yayın hatası (${error.errorCodeName}): bağlantıyı veya kanal adresini kontrol edin"
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) status = "Yayın yükleniyor…"
                if (state == Player.STATE_ENDED) status = "Yayın sona erdi"
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }

    LaunchedEffect(zappingMode, zappingIntervalSeconds, channels.size, childMode) {
        if (zappingMode) {
            while (true) {
                kotlinx.coroutines.delay(zappingIntervalSeconds * 1000L)
                val allowed = if (childMode) channels.filter(::isChildSafe) else channels
                if (allowed.isNotEmpty()) {
                    val next = allowed.firstOrNull { it.number - 1 > selected } ?: allowed.first()
                    playChannel(next)
                }
            }
        }
    }

    val normalizedVoiceQuery = voiceQuery.lowercase(java.util.Locale("tr", "TR"))
    val childFilteredChannels = if (childMode) channels.filter(::isChildSafe) else channels
    val visibleChannels = if (normalizedVoiceQuery.isBlank()) childFilteredChannels else childFilteredChannels.filter { it.name.lowercase(java.util.Locale("tr", "TR")).contains(normalizedVoiceQuery) || it.category.lowercase(java.util.Locale("tr", "TR")).contains(normalizedVoiceQuery) }
    val personalChannels = visibleChannels.filter { !favoritesOnly || ("channel:" + it.url) in favorites }
    val categories = childFilteredChannels.map { categoryName(it.category) }.distinct().sorted()
    val categoryChannels = childFilteredChannels.filter { categoryName(it.category) == activeCategory }
    val currentSet = if (activeCategory.isBlank()) childFilteredChannels else categoryChannels
    val pageCount = (currentSet.size + multiViewCount - 1) / multiViewCount
    val pageChannels = currentSet.drop(groupPage * multiViewCount).take(multiViewCount)

    MaterialTheme(colorScheme = darkColorScheme(primary = Orange, secondary = Orange, background = Navy, surface = Panel, onBackground = Color.White, onSurface = Color.White)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Navy).padding(if (fullScreen || multiView || youtubeMode) 0.dp else 12.dp)) {
            val landscape = maxWidth > maxHeight
            LaunchedEffect(landscape, youtubeMode, countryMode, epgMode, channelManagerMode, gestureSettingsMode, mediaLibraryMode) {
                if (!youtubeMode && !countryMode && !epgMode && !channelManagerMode && !gestureSettingsMode && !mediaLibraryMode) {
                    fullScreen = landscape
                    overlayList = false
                }
            }
            when {
                isInPip -> PlayerSurface(player, Modifier.fillMaxSize())
                mediaLibraryMode -> MediaLibraryScreen(
                    channels = childFilteredChannels, favorites = favorites,
                    onPlay = { channel -> mediaLibraryMode = false; playChannel(channel) },
                    onFavorite = { toggleChannelFavorite(it) }, onBack = { mediaLibraryMode = false }
                )
                gestureSettingsMode -> GestureSettingsScreen(
                    reverseSwipe = reverseSwipe, onReverseSwipe = { reverseSwipe = it; context.getSharedPreferences("edayaz_user_data", 0).edit().putBoolean("gesture_reverse_swipe", it).apply() },
                    tapToMute = tapToMute, onTapToMute = { tapToMute = it; context.getSharedPreferences("edayaz_user_data", 0).edit().putBoolean("gesture_tap_mute", it).apply() },
                    longPressFavorites = longPressFavorites, onLongPressFavorites = { longPressFavorites = it; context.getSharedPreferences("edayaz_user_data", 0).edit().putBoolean("gesture_long_favorites", it).apply() },
                    circleOpensCategories = circleOpensCategories, onCircleOpensCategories = { circleOpensCategories = it; context.getSharedPreferences("edayaz_user_data", 0).edit().putBoolean("gesture_circle_categories", it).apply() },
                    onBack = { gestureSettingsMode = false }
                )
                channelManagerMode -> ChannelManagerScreen(
                    channels = childFilteredChannels, health = channelHealth, alternates = alternateStreams,
                    onCheck = { checkChannelHealth(it) }, onSaveAlternate = { channel, url -> saveAlternate(channel, url) },
                    onBack = { channelManagerMode = false }, onPlay = { channel -> channelManagerMode = false; playChannel(channel) }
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
                                    channels = imported
                                    selected = 0
                                    playlistName = name + " • iptv-org"
                                    voiceQuery = ""
                                    activeCategory = ""
                                    groupPage = 0
                                    countryMode = false
                                    playChannel(imported.first())
                                    status = name + ": " + imported.size + " kanal yüklendi"
                                }
                            }.onFailure { status = name + " listesi alınamadı: " + (it.localizedMessage ?: "bağlantı hatası") }
                        }
                    }
                )
                epgMode -> EpgScreen(
                    channels = childFilteredChannels, programs = epgPrograms.filter { program -> childFilteredChannels.any { it.url == program.channelUrl } }, sourceUrl = epgUrl,
                    onSourceUrl = { epgUrl = it }, loading = epgLoading, status = epgStatus,
                    onLoad = { loadEpg() }, onBack = { epgMode = false },
                    onSelect = { channel -> epgMode = false; playChannel(channel) }
                )
                youtubeMode -> YoutubeSection(
                    query = youtubeQuery, onQuery = { youtubeQuery = it }, favorites = favorites,
                    onFavorite = { handle -> favorites = if (handle in favorites) favorites - handle else favorites + handle },
                    onBack = { youtubeMode = false }
                )
                multiView -> MultiViewScreen(
                    channels = pageChannels,
                    page = groupPage + 1,
                    pages = pageCount.coerceAtLeast(1),
                    layoutCount = multiViewCount,
                    onLayout = { count -> multiViewCount = count; groupPage = 0 },
                    onPage = { delta -> groupPage = (groupPage + delta).coerceIn(0, (pageCount - 1).coerceAtLeast(0)) },
                    onSelect = { ch -> multiView = false; categoryPicker = false; fullScreen = true; playChannel(ch) },
                    onClose = { multiView = false; categoryPicker = false; player.playWhenReady = true }
                )
                categoryPicker -> CategoryScreen(categories, onSelect = { cat -> activeCategory = cat; groupPage = 0; categoryPicker = false; multiView = true; player.pause() }, onClose = { categoryPicker = false })
                fullScreen -> {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        PlayerSurface(player, Modifier.fillMaxSize(), transitionKey = selected, resizeMode = playerResizeMode)
                        if (!overlayList) GestureLayer(
                            modifier = Modifier.fillMaxSize(),
                            onCircle = {
                                if (circleOpensCategories) { categoryPicker = true; player.pause() }
                                else { multiView = true; activeCategory = ""; groupPage = 0; overlayList = false; player.pause() }
                            },
                            onTap = {
                                if (tapToMute) player.volume = if (player.volume > 0f) 0f else 1f
                                else if (player.isPlaying) player.pause() else player.play()
                            },
                            onLongPress = {
                                if (longPressFavorites) favoritesOnly = true
                                overlayList = true
                            },
                            onSwipe = { rawDirection ->
                                val direction = if (reverseSwipe) -rawDirection else rawDirection
                                if (channels.isNotEmpty()) {
                                    val target = (selected + direction).coerceIn(0, channels.lastIndex)
                                    channels.getOrNull(target)?.let { playChannel(it) }
                                }
                            },
                            onDiagonal = { if (circleOpensCategories) { epgMode = true; fullScreen = false } else { categoryPicker = true; player.pause() } }
                        )
                        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("EDAYAZ TV", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli kanal ara", tint = Orange) }; TextButton(onClick = { overlayList = true }) { Text("KANALLAR", color = Orange) }; IconButton(onClick = { fullScreen = false; overlayList = false }) { Icon(Icons.Default.Close, "Tam ekrandan çık", tint = Color.White) } }
                        }
                        if (overlayList) {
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
                                items(if (favoritesOnly) personalChannels else visibleChannels) { ch ->
                                    Column(
                                        Modifier.width(66.dp).fillMaxHeight()
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected == ch.number - 1) Color(0xAA704018) else Color(0x55303A4A))
                                            .border(1.dp, if (selected == ch.number - 1) Orange else Color.Transparent, RoundedCornerShape(9.dp))
                                            .clickable { overlayList = false; playChannel(ch) }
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
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("EDAYAZ", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black)
                                    Text(" TV", color = Orange, fontSize = 23.sp, fontWeight = FontWeight.Black)
                                }
                                Text("${channels.size} kanal • ${playlistName}", color = Muted, fontSize = 10.sp, maxLines = 1)
                            }
                            IconButton(onClick = { startVoiceSearch() }) { Icon(Icons.Default.Mic, "Sesli kanal ara", tint = Orange) }
                            TextButton(onClick = { countryMode = true; fullScreen = false }) { Text("🌍 Dünya", color = Orange, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { epgMode = true; fullScreen = false }) { Text("📅 Rehber", color = Orange, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { channelManagerMode = true; fullScreen = false }) { Text("⚙ Kanallar", color = Orange, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { gestureSettingsMode = true; fullScreen = false }) { Text("👆 Jestler", color = Orange, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { mediaLibraryMode = true; fullScreen = false }) { Text("🎬 Filmler", color = Orange, fontWeight = FontWeight.Bold) }
                            TextButton(onClick = { youtubeMode = true }, enabled = !childMode) { Text(if (childMode) "▶ YouTube kilitli" else "▶ YouTube", color = Orange, fontWeight = FontWeight.Bold) }
                            Button(onClick = { picker.launch(arrayOf("*/*")) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Text("Liste yükle", fontSize = 11.sp) }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                TextButton(onClick = { profileMenuExpanded = true }) { Text("👤 $activeProfile ▾", color = Orange, fontWeight = FontWeight.Bold, maxLines = 1) }
                                DropdownMenu(expanded = profileMenuExpanded, onDismissRequest = { profileMenuExpanded = false }) {
                                    profiles.forEach { profile ->
                                        DropdownMenuItem(text = { Text(profile) }, onClick = { activateProfile(profile); profileMenuExpanded = false })
                                    }
                                    DropdownMenuItem(text = { Text("+ Yeni profil oluştur") }, onClick = { profileMenuExpanded = false; newProfileName = ""; showNewProfileDialog = true })
                                }
                            }
                            FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly }, label = { Text(if (favoritesOnly) "★ Favorilerim" else "☆ Tümü") })
                            FilterChip(selected = childMode, onClick = {
                                childPinPurpose = if (childMode) "disable" else if (childPin.isBlank()) "setup" else "enable"
                                childPinInput = ""; showChildPinDialog = true
                            }, label = { Text(if (childMode) "🧒 Çocuk modu" else "Çocuk modu") })
                            FilterChip(selected = zappingMode, onClick = { val enabled = !zappingMode; zappingMode = enabled; status = if (enabled) "TV zap başladı" else "TV zap kapatıldı" }, label = { Text(if (zappingMode) "⚡ Zap açık" else "⚡ Zap") })
                            TextButton(onClick = { zappingIntervalSeconds = when (zappingIntervalSeconds) { 10 -> 15; 15 -> 30; else -> 10 } }) { Text("${zappingIntervalSeconds}s", color = Orange, fontSize = 10.sp) }
                            Text("Kişisel TV alanı", color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                        }
                        if (showChildPinDialog) {
                            AlertDialog(
                                onDismissRequest = { showChildPinDialog = false },
                                title = { Text(when (childPinPurpose) { "setup" -> "Çocuk modu PIN'i oluştur"; "enable" -> "Çocuk modunu aç"; else -> "Çocuk modunu kapat" }) },
                                text = {
                                    Column {
                                        Text("4–8 haneli PIN kullanın. Çocuk modunda yetişkin etiketi taşıyan kanal adları ve kategorileri gizlenir.", color = Muted, fontSize = 12.sp)
                                        OutlinedTextField(value = childPinInput, onValueChange = { childPinInput = it.filter(Char::isDigit).take(8) }, singleLine = true, label = { Text(if (childPinPurpose == "setup") "Yeni PIN" else "PIN") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        when (childPinPurpose) {
                                            "setup" -> if (childPinInput.length in 4..8) {
                                                childPin = childPinInput
                                                childMode = true
                                                context.getSharedPreferences("edayaz_user_data", 0).edit().putString("child_mode_pin", childPin).apply()
                                            }
                                            "enable" -> if (childPinInput == childPin) childMode = true
                                            "disable" -> if (childPinInput == childPin) childMode = false
                                        }
                                        if (childPinPurpose == "disable" && childPinInput != childPin) status = "PIN yanlış"
                                        if (childPinPurpose == "enable" && childPinInput != childPin) status = "PIN yanlış"
                                        if (childPinPurpose == "setup" && childPinInput.length !in 4..8) status = "PIN en az 4 haneli olmalı"
                                        if (childMode && selected in channels.indices && !isChildSafe(channels[selected])) childFilteredChannels.firstOrNull()?.let { playChannel(it) }
                                        showChildPinDialog = false
                                    }) { Text("Onayla") }
                                },
                                dismissButton = { TextButton(onClick = { showChildPinDialog = false }) { Text("İptal") } }
                            )
                        }
                        if (showNewProfileDialog) {
                            AlertDialog(
                                onDismissRequest = { showNewProfileDialog = false },
                                title = { Text("Yeni profil") },
                                text = { OutlinedTextField(value = newProfileName, onValueChange = { newProfileName = it.take(24) }, singleLine = true, label = { Text("Profil adı") }) },
                                confirmButton = { TextButton(onClick = {
                                    val name = newProfileName.trim()
                                    if (name.isNotBlank() && profiles.none { it.equals(name, true) } && profiles.size < 8) {
                                        profiles = profiles + name
                                        context.getSharedPreferences("edayaz_user_data", 0).edit().putStringSet("profiles", HashSet(profiles)).apply()
                                        activateProfile(name)
                                    }
                                    showNewProfileDialog = false
                                }) { Text("Oluştur") } },
                                dismissButton = { TextButton(onClick = { showNewProfileDialog = false }) { Text("Vazgeç") } }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (landscape) {
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1.35f)) {
                                    PlayerSurface(player, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp)), onClick = { fullScreen = true }, transitionKey = selected, resizeMode = playerResizeMode)
                                    Text(status, color = if (isPlaying) Orange else Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 5.dp))
                                    UrlControls(streamUrl, { streamUrl = it }, { playUrl() }, { player.pause() })
                                    PlaybackTools(playbackSpeed, { speed -> playbackSpeed = speed; player.setPlaybackSpeed(speed) }, playerResizeMode, { mode -> playerResizeMode = mode })
                                    CastControlRow(onCast = { castCurrentChannel() })
                                    Button(onClick = { fullScreen = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Fullscreen, null); Text(" Tam ekran") }
                                }
                                ChannelList(personalChannels, selected, favorites, Modifier.weight(1f), { playChannel(it) }, { toggleChannelFavorite(it) })
                            }
                        } else {
                            PlayerSurface(player, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)), onClick = { fullScreen = true }, transitionKey = selected, resizeMode = playerResizeMode)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(status, color = if (isPlaying) Orange else Muted, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { fullScreen = true }) { Icon(Icons.Default.Fullscreen, "Tam ekran", tint = Orange) }
                            }
                            UrlControls(streamUrl, { streamUrl = it }, { playUrl() }, { player.pause() })
                            PlaybackTools(playbackSpeed, { speed -> playbackSpeed = speed; player.setPlaybackSpeed(speed) }, playerResizeMode, { mode -> playerResizeMode = mode })
                            CastControlRow(onCast = { castCurrentChannel() })
                            Spacer(Modifier.height(7.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (voiceQuery.isBlank()) "KANALLAR • ${channels.size}" else voiceQuery + " • " + visibleChannels.size + " sonuç", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                if (voiceQuery.isNotBlank()) TextButton(onClick = { voiceQuery = "" }) { Text("Temizle", color = Orange) }
                            }
                            ChannelList(personalChannels, selected, favorites, Modifier.weight(1f), { playChannel(it) }, { toggleChannelFavorite(it) })
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun MediaLibraryScreen(
    channels: List<TvChannel>, favorites: Set<String>,
    onPlay: (TvChannel) -> Unit, onFavorite: (TvChannel) -> Unit, onBack: () -> Unit
) {
    var tab by remember { mutableStateOf("Filmler") }
    var query by remember { mutableStateOf("") }
    val vod = channels.filter { channel ->
        val group = channel.category.lowercase(Locale.ROOT)
        group.contains("vod") || group.contains("movie") || group.contains("film") ||
            group.contains("sinema") || group.contains("series") || group.contains("dizi")
    }
    val itemsForTab = vod.filter { channel ->
        val group = channel.category.lowercase(Locale.ROOT)
        val series = group.contains("series") || group.contains("dizi") ||
            Regex("s\\d{1,2}e\\d{1,2}|season|sezon|episode|bölüm").containsMatchIn(channel.name.lowercase(Locale.ROOT))
        val matchesTab = if (tab == "Diziler") series else !series
        matchesTab && (query.isBlank() || channel.name.contains(query, true) || channel.category.contains(query, true))
    }
    Column(Modifier.fillMaxSize().background(Navy).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Orange) }
            Column(Modifier.weight(1f)) {
                Text("FİLM VE DİZİ MERKEZİ", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                Text("${vod.size} VOD kaydı • mevcut M3U listelerinden", color = Muted, fontSize = 10.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = tab == "Filmler", onClick = { tab = "Filmler" }, label = { Text("Filmler") })
            FilterChip(selected = tab == "Diziler", onClick = { tab = "Diziler" }, label = { Text("Diziler") })
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("İçerik ara") })
        if (vod.isEmpty()) {
            Text("Bu kanal listesinde VOD/film/dizi kategorisi bulunamadı. Film ve dizi M3U listenizi 'Liste yükle' ile içe aktarın.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
        } else if (itemsForTab.isEmpty()) {
            Text("Bu sekmede içerik bulunamadı.", color = Muted, modifier = Modifier.padding(16.dp))
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(itemsForTab, key = { it.url }) { channel ->
                    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().clickable { onPlay(channel) }.padding(9.dp)) {
                            if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name, modifier = Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(8.dp)))
                            else Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF26364D)), contentAlignment = Alignment.Center) {
                                Text(if (tab == "Diziler") "SERİ" else "FİLM", color = Orange, fontWeight = FontWeight.Black)
                            }
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 2, modifier = Modifier.padding(top = 7.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(channel.category, color = Muted, fontSize = 9.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { onFavorite(channel) }, modifier = Modifier.size(30.dp)) {
                                    Icon(if (("channel:" + channel.url) in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favori", tint = Orange, modifier = Modifier.size(17.dp))
                                }
                            }
                            Button(onClick = { onPlay(channel) }, modifier = Modifier.fillMaxWidth()) { Text("Oynat") }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun GestureSettingsScreen(
    reverseSwipe: Boolean, onReverseSwipe: (Boolean) -> Unit,
    tapToMute: Boolean, onTapToMute: (Boolean) -> Unit,
    longPressFavorites: Boolean, onLongPressFavorites: (Boolean) -> Unit,
    circleOpensCategories: Boolean, onCircleOpensCategories: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Navy).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Orange) }
            Text("KİŞİSEL JEST AYARLARI", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
        Text("Tam ekran oynatıcıdaki dokunma hareketlerini kişiselleştirin.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        GestureSettingRow("Sağa/sola kaydırma yönünü ters çevir", "Kanal geçiş yönünü değiştirir.", reverseSwipe, onReverseSwipe)
        GestureSettingRow("Kısa dokunuş sesi aç/kapat yapsın", "Kapalıyken oynat/duraklat çalışır.", tapToMute, onTapToMute)
        GestureSettingRow("Uzun basış favori kanalları açsın", "Kapalıyken tüm kanal şeridini açar.", longPressFavorites, onLongPressFavorites)
        GestureSettingRow("Daire hareketi kategorileri açsın", "Kapalıyken çoklu TV ekranını açar. Çapraz hareket bu durumda EPG'yi açar.", circleOpensCategories, onCircleOpensCategories)
    }
}

@Composable
private fun GestureSettingRow(title: String, description: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).clip(RoundedCornerShape(12.dp)).background(Panel).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(description, color = Muted, fontSize = 10.sp)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}


@Composable
private fun ChannelManagerScreen(
    channels: List<TvChannel>, health: Map<String, String>, alternates: Map<String, String>,
    onCheck: (TvChannel) -> Unit, onSaveAlternate: (TvChannel, String) -> Unit,
    onBack: () -> Unit, onPlay: (TvChannel) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("Tümü") }
    var hideDuplicates by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TvChannel?>(null) }
    var alternateText by remember { mutableStateOf("") }
    val duplicateKeys = remember(channels) { channels.groupBy { normalizeEpgName(it.name) }.filterValues { it.size > 1 }.keys }
    val seen = mutableSetOf<String>()
    val filtered = channels.filter { channel ->
        val q = query.trim().lowercase(Locale.ROOT)
        val nameMatches = q.isBlank() || channel.name.lowercase(Locale.ROOT).contains(q) || channel.category.lowercase(Locale.ROOT).contains(q)
        val text = (channel.name + " " + channel.category).uppercase(Locale.ROOT)
        val qualityMatches = when (quality) {
            "4K" -> Regex("(^|[^A-Z0-9])4K([^A-Z0-9]|$)|UHD").containsMatchIn(text)
            "FHD" -> Regex("FHD|1080P").containsMatchIn(text)
            "HD" -> Regex("(^|[^A-Z0-9])HD([^A-Z0-9]|$)|720P").containsMatchIn(text)
            "SD" -> !Regex("4K|UHD|FHD|1080P|(^|[^A-Z0-9])HD([^A-Z0-9]|$)|720P").containsMatchIn(text)
            else -> true
        }
        val unique = !hideDuplicates || seen.add(normalizeEpgName(channel.name))
        nameMatches && qualityMatches && unique
    }
    Column(Modifier.fillMaxSize().background(Navy).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Orange) }
            Column(Modifier.weight(1f)) {
                Text("AKILLI KANAL YÖNETİMİ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text("${channels.size} kanal • ${duplicateKeys.size} yinelenen ad grubu", color = Muted, fontSize = 11.sp)
            }
        }
        OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Kanal veya kategori ara") })
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Tümü", "4K", "FHD", "HD", "SD").forEach { item ->
                FilterChip(selected = quality == item, onClick = { quality = item }, label = { Text(item) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = hideDuplicates, onCheckedChange = { hideDuplicates = it })
            Text("Aynı isimli kanalları grupla (yalnızca ilkini göster)", color = Muted, fontSize = 11.sp)
        }
        Text("${filtered.size} kanal gösteriliyor • Kalite etikete göre tahmin edilir; gerçek çözünürlük garantisi değildir.", color = Muted, fontSize = 10.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(filtered, key = { it.url }) { channel ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(channel.category + if (normalizeEpgName(channel.name) in duplicateKeys) " • yinelenen ad" else "", color = Muted, fontSize = 10.sp)
                            }
                            TextButton(onClick = { onPlay(channel) }) { Text("İZLE", color = Orange) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(health[channel.url] ?: "Bağlantı henüz test edilmedi", color = when {
                                health[channel.url]?.startsWith("Erişilebilir") == true -> Color(0xFF71D59A)
                                health[channel.url]?.contains("bulunamadı") == true -> Color(0xFFFF7777)
                                else -> Muted
                            }, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onCheck(channel) }) { Text("Bağlantıyı test et", fontSize = 10.sp) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (alternates[channel.url].isNullOrBlank()) "Alternatif yayın yok" else "Alternatif yayın kayıtlı", color = Muted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { editing = channel; alternateText = alternates[channel.url].orEmpty() }) { Text("Alternatif adres", fontSize = 10.sp) }
                        }
                    }
                }
            }
        }
    }
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Alternatif yayın adresi") },
            text = { Column {
                Text(editing?.name.orEmpty(), color = Muted, fontSize = 12.sp)
                OutlinedTextField(value = alternateText, onValueChange = { alternateText = it }, singleLine = true, label = { Text("HTTP / HTTPS adresi") })
                Text("Boş bırakarak kayıtlı alternatif adresi silebilirsiniz.", color = Muted, fontSize = 10.sp)
            } },
            confirmButton = { TextButton(onClick = { editing?.let { onSaveAlternate(it, alternateText) }; editing = null }) { Text("Kaydet") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("İptal") } }
        )
    }
}


@Composable
private fun EpgScreen(
    channels: List<TvChannel>, programs: List<TvProgram>, sourceUrl: String,
    onSourceUrl: (String) -> Unit, loading: Boolean, status: String,
    onLoad: () -> Unit, onBack: () -> Unit, onSelect: (TvChannel) -> Unit
) {
    val now = System.currentTimeMillis()
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    Column(Modifier.fillMaxSize().background(Navy).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Geri", tint = Orange) }
            Column(Modifier.weight(1f)) {
                Text("AKILLI TV REHBERİ", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text("Şimdi • Sırada • 36 saate kadar program", color = Muted, fontSize = 11.sp)
            }
        }
        OutlinedTextField(value = sourceUrl, onValueChange = onSourceUrl, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("XMLTV EPG adresi") }, placeholder = { Text("https://…/epg.xml.gz") })
        Button(onClick = onLoad, enabled = !loading && channels.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) {
            Text(if (loading) "Rehber yükleniyor…" else "↻ Rehberi güncelle")
        }
        Text(status, color = if (status.contains("eşleştirildi")) Orange else Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp))
        if (channels.isEmpty()) Text("Önce bir M3U kanal listesi yükleyin.", color = Color.White)
        else if (programs.isEmpty()) Text("Programlar kanal bazında gösterilir. EPG kanal kimlikleri M3U tvg-id veya kanal adlarıyla eşleşmelidir.", color = Muted, fontSize = 12.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(channels, key = { it.url }) { channel ->
                val channelPrograms = programs.filter { it.channelUrl == channel.url }.sortedBy { it.start }
                val current = channelPrograms.firstOrNull { it.start <= now && it.end > now }
                val next = channelPrograms.firstOrNull { it.start > now }
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(channel) },
                    colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!channel.logo.isNullOrBlank()) AsyncImage(model = channel.logo, contentDescription = channel.name, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                        else Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF26364D)), contentAlignment = Alignment.Center) {
                            Text(channel.number.toString(), color = Orange, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (current != null) Text("ŞİMDİ  ${timeFormat.format(Date(current.start))}–${timeFormat.format(Date(current.end))}  •  ${current.title}", color = Orange, fontSize = 11.sp, maxLines = 2)
                            else Text("Şu anda program bilgisi yok", color = Muted, fontSize = 11.sp)
                            if (next != null) Text("SIRADA  ${timeFormat.format(Date(next.start))}  •  ${next.title}", color = Color(0xFFB7C4D6), fontSize = 11.sp, maxLines = 2)
                        }
                        Icon(Icons.Default.ArrowBack, "Kanalı aç", tint = Muted, modifier = Modifier.graphicsLayer(rotationZ = 180f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureLayer(
    modifier: Modifier,
    onCircle: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onSwipe: (Int) -> Unit,
    onDiagonal: () -> Unit
) {
    Box(modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(false)
            val points = mutableListOf(down.position)
            var end = down.position
            var lastUptime = down.uptimeMillis
            var released = false

            // A stationary press lasting 550 ms opens the channel filmstrip.
            val timedOut = withTimeoutOrNull(550L) {
                while (!released) {
                    val event = awaitPointerEvent()
                    event.changes.forEach {
                        end = it.position
                        if (it.pressed) {
                            points.add(end)
                            lastUptime = it.uptimeMillis
                        } else {
                            released = true
                        }
                    }
                    if (released || hypot((end.x - down.position.x).toDouble(), (end.y - down.position.y).toDouble()) >= 28.0) {
                        return@withTimeoutOrNull false
                    }
                }
                false
            } == null

            if (timedOut && !released &&
                hypot((end.x - down.position.x).toDouble(), (end.y - down.position.y).toDouble()) < 28.0
            ) {
                onLongPress()
                while (!released) {
                    val event = awaitPointerEvent()
                    released = event.changes.none { it.pressed }
                }
                return@awaitEachGesture
            }

            while (!released) {
                val event = awaitPointerEvent()
                event.changes.forEach {
                    end = it.position
                    if (it.pressed) {
                        points.add(end)
                        lastUptime = it.uptimeMillis
                    } else {
                        released = true
                    }
                }
            }

            val start = points.first()
            val dxTap = end.x - start.x
            val dyTap = end.y - start.y
            val tapDistance = hypot(dxTap.toDouble(), dyTap.toDouble())
            if (points.size < 4) {
                if (lastUptime - down.uptimeMillis <= 300 && tapDistance < 28f) onTap()
                return@awaitEachGesture
            }
            val diagonal = start.x > size.width * .62f && start.y < size.height * .38f &&
                end.x < size.width * .38f && end.y > size.height * .62f
            val dx = end.x - start.x
            val dy = end.y - start.y
            val path = points.zipWithNext().sumOf { (a, b) -> hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()) }
            val closed = hypot(dx.toDouble(), dy.toDouble()) < minOf(size.width, size.height).toFloat() * .22 &&
                path > minOf(size.width, size.height).toFloat() * 1.0
            when {
                diagonal -> onDiagonal()
                closed -> onCircle()
                abs(dx) > size.width * .18f && abs(dx) > abs(dy) * 1.25f -> onSwipe(if (dx < 0f) 1 else -1)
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
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_FIT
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
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            } },
            update = { it.setPlayer(player); it.useController = onClick == null; it.resizeMode = resizeMode },
            modifier = Modifier.fillMaxSize()
        )
        if (onClick != null) Box(Modifier.fillMaxSize().clickable(onClick = onClick))
    }
}

@Composable
private fun CastControlRow(onCast: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AndroidView(factory = { ctx ->
            // Use a dedicated theme with an explicitly opaque colorBackground.
            // Android 16 on some OEM devices resolves the app/window background to #00000000;
            // MediaRouterThemeHelper rejects that value while constructing MediaRouteButton.
            val castContext = ContextThemeWrapper(ctx, R.style.CastButtonTheme)
            MediaRouteButton(castContext).also { button ->
                CastButtonFactory.setUpMediaRouteButton(castContext, button)
            }
        }, modifier = Modifier.size(42.dp))
        Button(onClick = onCast, modifier = Modifier.weight(1f)) { Text("Chromecast'e aktar") }
    }
}


@Composable
private fun PlaybackTools(speed: Float, onSpeed: (Float) -> Unit, resizeMode: Int, onResize: (Int) -> Unit) {
    val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
    val nextSpeed = speeds[(speeds.indexOf(speed).takeIf { it >= 0 }?.plus(1) ?: 1) % speeds.size]
    val resizeModes = listOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_ZOOM, AspectRatioFrameLayout.RESIZE_MODE_FILL)
    val resizeLabel = when (resizeMode) {
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Yakınlaştır"
        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Doldur"
        else -> "Sığdır"
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onSpeed(nextSpeed) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text("Hız: ${speed}x → ${nextSpeed}x", fontSize = 10.sp)
        }
        OutlinedButton(onClick = { onResize(resizeModes[(resizeModes.indexOf(resizeMode) + 1) % resizeModes.size]) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text("Görüntü: $resizeLabel", fontSize = 10.sp)
        }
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
private fun ChannelList(channels: List<TvChannel>, selected: Int, favorites: Set<String>, modifier: Modifier, onSelect: (TvChannel) -> Unit, onFavorite: (TvChannel) -> Unit) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        items(channels, key = { it.url }) { ch -> ChannelRow(ch, selected == ch.number - 1, ("channel:" + ch.url) in favorites, Modifier.fillMaxWidth(), { onSelect(ch) }, { onFavorite(ch) }) }
    }
}

@Composable
private fun ChannelRow(ch: TvChannel, selected: Boolean, favorite: Boolean, modifier: Modifier, onClick: () -> Unit, onFavorite: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(11.dp)).background(if (selected) Color(0xFF382719) else Panel)
        .border(1.dp, if (selected) Orange else Color(0xFF263449), RoundedCornerShape(11.dp))
        .clickable(onClick = onClick).padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!ch.logo.isNullOrBlank()) AsyncImage(model = ch.logo, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(7.dp)))
        else Box(Modifier.size(34.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFF263449)), contentAlignment = Alignment.Center) {
            Text(ch.number.toString(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1)
            Text(ch.category, color = Muted, fontSize = 10.sp, maxLines = 1)
        }
        IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) {
            Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favoriye ekle/çıkar", tint = if (favorite) Orange else Muted, modifier = Modifier.size(18.dp))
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
private fun MultiViewScreen(channels: List<TvChannel>, page: Int, pages: Int, layoutCount: Int, onLayout: (Int) -> Unit, onPage: (Int) -> Unit, onSelect: (TvChannel) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(4, 6, 9, 10).forEach { count ->
                FilterChip(selected = layoutCount == count, onClick = { onLayout(count) }, label = { Text("$count ekran") })
            }
        }
        var dragDistance by remember { mutableFloatStateOf(0f) }
        LazyVerticalGrid(columns = GridCells.Fixed(if (layoutCount <= 4) 2 else 3), modifier = Modifier.weight(1f).pointerInput(page, pages) {
            detectHorizontalDragGestures(onDragEnd = {
                if (dragDistance < -70f) onPage(1) else if (dragDistance > 70f) onPage(-1)
                dragDistance = 0f
            }) { change, amount -> change.consume(); dragDistance += amount }
        }, contentPadding = PaddingValues(3.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(channels.size) { i ->
                val ch = channels[i]
                Column(Modifier.clip(RoundedCornerShape(10.dp)).background(Panel).border(1.dp, if (audioIndex == i) Orange else Color(0xFF34445A), RoundedCornerShape(10.dp))) {
                    AndroidView(factory = { ctx -> PlayerView(ctx).apply { useController = false; resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM; setPlayer(players[i]) } }, update = { it.setPlayer(players[i]) }, modifier = Modifier.fillMaxWidth().aspectRatio(16f/9f).clickable { onSelect(ch) })
                    Row(Modifier.fillMaxWidth().clickable { onSelect(ch) }.padding(horizontal = 7.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
    var selectedTab by remember { mutableStateOf("Hazır kanallar") }
    var webUrl by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Navy).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (webUrl != null) webUrl = null else onBack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Text("YouTube Canlı TV", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        if (webUrl != null) {
            AndroidView(factory = { ctx -> WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = true
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                loadUrl(webUrl!!)
            } }, update = { if (it.url != webUrl) it.loadUrl(webUrl!!) }, modifier = Modifier.fillMaxSize())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedTab == "Hazır kanallar", onClick = { selectedTab = "Hazır kanallar" }, label = { Text("Resmî kanallar") })
                FilterChip(selected = selectedTab == "Canlı ara", onClick = { selectedTab = "Canlı ara" }, label = { Text("Canlı yayın ara") })
            }
            if (selectedTab == "Canlı ara") {
                OutlinedTextField(value = query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("YouTube'da canlı yayın ara") }, trailingIcon = {
                    IconButton(onClick = { webUrl = "https://www.youtube.com/results?search_query=${Uri.encode(query)}&sp=EgJAAQ%3D%3D" }) { Icon(Icons.Default.Search, null) }
                })
                Text("Arama sonuçları YouTube'un canlı yayın filtresiyle açılır.", color = Muted, fontSize = 11.sp)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(youtubeChannels) { ch ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Panel).clickable { webUrl = "https://www.youtube.com/${ch.handle}/live" }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ch.name, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("${ch.category} • YouTube resmî kanal sayfası", color = Muted, fontSize = 10.sp)
                            }
                            IconButton(onClick = { onFavorite(ch.handle) }) { Icon(if (ch.handle in favorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Orange) }
                        }
                    }
                }
            }
        }
    }
}
