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
    val favorites: Set<String>,
    val lockedUrls: Set<String>,
    val preferences: Map<String, String>
)

internal object TvBackupManager {
    private const val MAX_ENTRY_BYTES = 15 * 1024 * 1024

    fun create(
        context: Context,
        playlist: String,
        favorites: Set<String>,
        lockedUrls: Set<String>
    ): ByteArray {
        val prefs = context.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE)
        val metadata = JSONObject().apply {
            put("format", "EDAYAZ-TV-BACKUP")
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("favorites", JSONArray(favorites.toList()))
            put("lockedUrls", JSONArray(lockedUrls.toList()))
            put("preferences", JSONObject().apply {
                listOf("tv_last_channel_url", "tv_last_channel_name", "youtube_last_url", "radio_visualizer_style")
                    .forEach { key -> if (prefs.contains(key)) put(key, prefs.all[key]) }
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
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    require(entry.name.startsWith("/") .not() && !entry.name.contains("..")) { "Yedek dosyasında geçersiz yol var." }
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = zip.read(chunk)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_ENTRY_BYTES) { "Yedek içindeki dosya çok büyük." }
                        buffer.write(chunk, 0, n)
                    }
                    entries[entry.name] = buffer.toByteArray()
                }
                zip.closeEntry()
            }
        }
        val playlist = entries["channels.m3u"]?.toString(Charsets.UTF_8)
            ?: error("Bu dosyada EDAYAZ TV kanal listesi bulunamadı.")
        val metadata = JSONObject(entries["backup.json"]?.toString(Charsets.UTF_8) ?: "{}")
        require(metadata.optString("format") == "EDAYAZ-TV-BACKUP") { "Yedek dosya biçimi tanınmadı." }
        val favorites = metadata.optJSONArray("favorites").toStringSet()
        val locked = metadata.optJSONArray("lockedUrls").toStringSet()
        val preferences = linkedMapOf<String, String>()
        val prefObject = metadata.optJSONObject("preferences") ?: JSONObject()
        listOf("tv_last_channel_url", "tv_last_channel_name", "youtube_last_url", "radio_visualizer_style").forEach { key ->
            if (prefObject.has(key)) preferences[key] = prefObject.opt(key).toString()
        }
        return TvBackupPayload(playlist, favorites, locked, preferences)
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return buildSet { for (i in 0 until length()) optString(i).takeIf { it.isNotBlank() }?.let(::add) }
    }
}
