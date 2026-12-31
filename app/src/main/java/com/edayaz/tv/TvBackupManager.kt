package com.edayaz.tv

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.io.ByteArrayOutputStream

internal data class TvBackupPayload(
    val playlist: String,
    val countryPlaylist: String,
    val worldPlaylist: String,
    val favorites: Set<String>,
    val lockedUrls: Set<String>,
    val preferences: Map<String, Any>,
    val profiles: Map<String, String>
)

internal object TvBackupManager {
    private const val MAX_ENTRY_BYTES = 15 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 50 * 1024 * 1024

    fun create(
        context: Context,
        playlist: String,
        favorites: Set<String>,
        lockedUrls: Set<String>,
        countryPlaylist: String = "",
        worldPlaylist: String = ""
    ): ByteArray {
        val prefs = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE)
        val metadata = JSONObject().apply {
            put("format", "EDAYAZ-TV-BACKUP")
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("favorites", JSONArray(favorites.toList()))
            put("lockedUrls", JSONArray(lockedUrls.toList()))
            put("preferences", JSONObject().apply {
                prefs.all.forEach { (key, value) ->
                    if (key != "tv_favorites" && key != "nonworking_channel_urls" && key != "channel_failure_counts") {
                        when (value) {
                            is Set<*> -> put(key, JSONArray(value.filterIsInstance<String>()))
                            is String, is Boolean, is Int, is Long, is Float -> put(key, value)
                        }
                    }
                }
            })
        }.toString()
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun add(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            add("channels.m3u", playlist)
            if (countryPlaylist.isNotBlank()) add("world-country.m3u", countryPlaylist)
            if (worldPlaylist.isNotBlank()) add("world-pool.m3u", worldPlaylist)
            add("backup.json", metadata)
            val profileDir = java.io.File(context.filesDir, "playlist_profiles")
            profileDir.listFiles()?.filter { it.isFile && it.extension.equals("m3u", true) }?.forEach { file ->
                if (file.length() <= MAX_ENTRY_BYTES) add("profiles/${file.name}", file.readText(Charsets.UTF_8))
            }
        }
        return out.toByteArray()
    }

    fun read(input: InputStream): TvBackupPayload {
        val entries = linkedMapOf<String, ByteArray>()
        var archiveBytes = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    require(!entry.name.startsWith("/") && !entry.name.contains("..")) { "Yedek dosyasında geçersiz yol var." }
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = zip.read(chunk)
                        if (n < 0) break
                        total += n
                        archiveBytes += n
                        require(total <= MAX_ENTRY_BYTES && archiveBytes <= MAX_TOTAL_BYTES) { "Yedek içindeki toplam veri boyutu sınırı aşıldı." }
                        buffer.write(chunk, 0, n)
                    }
                    entries[entry.name] = buffer.toByteArray()
                }
                zip.closeEntry()
            }
        }
        val playlist = entries["channels.m3u"]?.toString(Charsets.UTF_8)
            ?: error("Bu dosyada EDAYAZ TV kanal listesi bulunamadı.")
        val countryPlaylist = entries["world-country.m3u"]?.toString(Charsets.UTF_8).orEmpty()
        val worldPlaylist = entries["world-pool.m3u"]?.toString(Charsets.UTF_8).orEmpty()
        val metadata = JSONObject(entries["backup.json"]?.toString(Charsets.UTF_8) ?: "{}")
        require(metadata.optString("format") == "EDAYAZ-TV-BACKUP") { "Yedek dosya biçimi tanınmadı." }
        val favorites = metadata.optJSONArray("favorites").toStringSet()
        val locked = metadata.optJSONArray("lockedUrls").toStringSet()
        val preferences = linkedMapOf<String, Any>()
        val prefObject = metadata.optJSONObject("preferences") ?: JSONObject()
        val keys = prefObject.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = prefObject.opt(key)
            when (value) {
                is String, is Boolean, is Int, is Long, is Double -> preferences[key] = value
                is org.json.JSONArray -> preferences[key] = value.toStringSet()
            }
        }
        val profiles = entries.filterKeys { it.startsWith("profiles/") }
            .mapKeys { it.key.removePrefix("profiles/") }
            .mapValues { it.value.toString(Charsets.UTF_8) }
            .filterKeys { it.matches(Regex("[A-Za-z0-9 _-]{1,60}\\.m3u")) }
        return TvBackupPayload(playlist, countryPlaylist, worldPlaylist, favorites, locked, preferences, profiles)
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return buildSet { for (i in 0 until length()) optString(i).takeIf { it.isNotBlank() }?.let(::add) }
    }
}
