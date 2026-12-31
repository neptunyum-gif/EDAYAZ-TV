package com.edayaz.tv

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.Data
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class TvChannelCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_PLAYLIST = "playlist_path"
        const val KEY_PROFILE = "profile"
        const val NOTIFICATION_ID = 7402
        private const val CHANNEL_ID = "tv_channel_check"

        fun request(playlist: File, profile: Int = 1) =
            OneTimeWorkRequestBuilder<TvChannelCheckWorker>()
                .setInputData(workDataOf(KEY_PLAYLIST to playlist.absolutePath, KEY_PROFILE to profile))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .addTag("edayaz-tv-channel-check")
                .build()
    }

    private data class Entry(val name: String, val url: String)
    private data class Failure(val name: String, val url: String, val reason: String)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) return@withContext Result.retry()

        val playlist = inputData.getString(KEY_PLAYLIST)?.let(::File)
            ?: return@withContext Result.failure()
        if (!playlist.isFile || playlist.length() > 12_000_000L) return@withContext Result.failure()

        val entries = parseEntries(playlist.readText(Charsets.UTF_8))
        if (entries.isEmpty()) return@withContext Result.failure()

        createNotificationChannel()
        setForeground(foregroundInfo("Kanal kontrolü başlıyor", 0, entries.size))
        val profile = inputData.getInt(KEY_PROFILE, 1).coerceIn(0, 2)
        val timeout = when (profile) { 0 -> 2500; 2 -> 7000; else -> 4500 }
        val checkpoint = File(applicationContext.filesDir, "channel_check_checkpoint.json")
        val failures = mutableListOf<Failure>()
        var startIndex = 0
        runCatching {
            val saved = org.json.JSONObject(checkpoint.readText(Charsets.UTF_8))
            startIndex = saved.optInt("done", 0).coerceIn(0, entries.size)
            val savedFailures = saved.optJSONArray("failures") ?: org.json.JSONArray()
            for (i in 0 until savedFailures.length()) {
                val item = savedFailures.optJSONObject(i) ?: continue
                failures += Failure(item.optString("name"), item.optString("url"), item.optString("reason"))
            }
        }
        fun saveCheckpoint(done: Int) {
            val array = org.json.JSONArray()
            failures.forEach { failure -> array.put(org.json.JSONObject().put("name", failure.name).put("url", failure.url).put("reason", failure.reason)) }
            checkpoint.writeText(org.json.JSONObject().put("done", done).put("failures", array).toString(), Charsets.UTF_8)
        }
        for (index in startIndex until entries.size) {
            if (isStopped) { saveCheckpoint(index); return@withContext Result.failure() }
            val currentCaps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (currentCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
                saveCheckpoint(index)
                return@withContext Result.retry()
            }
            val entry = entries[index]
            val reason = checkUrl(entry.url, timeout)
            val afterCheckCaps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (afterCheckCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
                saveCheckpoint(index)
                return@withContext Result.retry()
            }
            if (reason != null) failures += Failure(entry.name, entry.url, reason)
            val done = index + 1
            saveCheckpoint(done)
            setProgress(workDataOf("done" to done, "total" to entries.size, "failed" to failures.size))
            if (done % 5 == 0 || done == entries.size) {
                setForeground(foregroundInfo("Kontrol: $done / ${entries.size} • Hatalı: ${failures.size}", done, entries.size))
            }
        }
        checkpoint.delete()
        val prefs = applicationContext.getSharedPreferences("edayaz-tv", Context.MODE_PRIVATE)
        val counts = runCatching { org.json.JSONObject(prefs.getString("channel_failure_counts", "{}") ?: "{}") }.getOrDefault(org.json.JSONObject())
        val failedNow = failures.map { it.url }.toSet()
        entries.forEach { entry ->
            if (entry.url in failedNow) counts.put(entry.url, counts.optInt(entry.url, 0) + 1)
            else counts.remove(entry.url)
        }
        val repeatedlyFailed = buildSet {
            val iterator = counts.keys()
            while (iterator.hasNext()) {
                val key = iterator.next()
                if (counts.optInt(key, 0) >= 3) add(key)
            }
        }
        prefs.edit().putString("channel_failure_counts", counts.toString())
            .putStringSet("nonworking_channel_urls", repeatedlyFailed).apply()

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val reportDir = File(applicationContext.filesDir, "channel_reports").apply { mkdirs() }
        val csv = File(reportDir, "calismayan_kanallar_$stamp.csv")
        val xlsx = File(reportDir, "calismayan_kanallar_$stamp.xlsx")
        csv.writeText(buildString {
            append("Kanal;Yayin URL;Hata nedeni\n")
            failures.forEach { append(csvCell(it.name)).append(';').append(csvCell(it.url)).append(';').append(csvCell(it.reason)).append('\n') }
        }, Charsets.UTF_8)
        writeXlsx(xlsx, failures)
        notifyFinished(entries.size, failures.size)
        Result.success(workDataOf(
            "total" to entries.size,
            "failed" to failures.size,
            "csv_path" to csv.absolutePath,
            "xlsx_path" to xlsx.absolutePath
        ))
    }

    private fun parseEntries(text: String): List<Entry> {
        val result = mutableListOf<Entry>()
        var name = "Kanal"
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("#EXTINF", true)) name = line.substringAfterLast(',').trim().ifBlank { "Kanal ${result.size + 1}" }
            else if (line.startsWith("http://", true) || line.startsWith("https://", true)) {
                if (line.length <= 8192) result += Entry(name, line)
                name = "Kanal ${result.size + 1}"
            }
        }
        return result.distinctBy { it.url }
    }

    private fun checkUrl(url: String, timeout: Int): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"; connectTimeout = timeout; readTimeout = timeout
                instanceFollowRedirects = true; useCaches = false
            }
            var code = connection.responseCode
            connection.disconnect(); connection = null
            if (code in 200..399) return null
            // Many IPTV origins reject HEAD; verify with a tiny ranged GET before failing.
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; setRequestProperty("Range", "bytes=0-0")
                connectTimeout = timeout; readTimeout = timeout; instanceFollowRedirects = true; useCaches = false
            }
            code = connection.responseCode
            when (code) {
                in 200..299 -> null
                in 400..499 -> "Sunucu HTTP $code yanıtı verdi"
                in 500..599 -> "Yayın sunucusu yanıt vermiyor (HTTP $code)"
                else -> "Beklenmeyen HTTP yanıtı: $code"
            }
        } catch (_: java.net.SocketTimeoutException) {
            "Zaman aşımı"
        } catch (e: java.net.UnknownHostException) {
            "Sunucu adresi çözümlenemedi"
        } catch (e: java.net.ConnectException) {
            "Sunucuya bağlantı kurulamadı"
        } catch (e: Exception) {
            "Bağlantı hatası: ${e.javaClass.simpleName}"
        } finally { connection?.disconnect() }
    }

    private fun csvCell(value: String) = "\"" + value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\""

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "TV kanal kontrolü", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun foregroundInfo(text: String, done: Int, total: Int): ForegroundInfo {
        val intent = Intent(applicationContext, MainActivity::class.java)
        val pending = PendingIntent.getActivity(applicationContext, 7402, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("EDAYAZ TV • Kanal kontrolü")
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(done < total)
            .setProgress(total, done, total <= 0)
            .setOnlyAlertOnce(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private fun notifyFinished(total: Int, failed: Int) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = PendingIntent.getActivity(applicationContext, 7403, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        manager.notify(NOTIFICATION_ID + 1, NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("EDAYAZ TV • Kontrol tamamlandı")
            .setContentText("$total kanal kontrol edildi • $failed sorunlu kanal")
            .setContentIntent(intent).setAutoCancel(true).build())
    }

    private fun writeXlsx(file: File, failures: List<Failure>) {
        val rows = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            fun cell(ref: String, value: String) {
                append("<row r=\"").append(ref.filter(Char::isDigit)).append("\"><c r=\"").append(ref)
                    .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                    .append(xml(value)).append("</t></is></c></row>")
            }
            append("<row r=\\"1\\">")
            listOf("Kanal", "Yayın URL", "Hata nedeni").forEachIndexed { col, value ->
                val letter = ('A'.code + col).toChar()
                append("<c r=\\"").append(letter).append("1\\" t=\\"inlineStr\\"><is><t>")
                    .append(xml(value)).append("</t></is></c>")
            }
            append("</row>")
            failures.forEachIndexed { i, f ->
                val row = i + 2
                append("<row r=\"").append(row).append("\">")
                listOf(f.name, f.url, f.reason).forEachIndexed { col, value ->
                    val letter = ('A'.code + col).toChar()
                    append("<c r=\"").append(letter).append(row).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(xml(value)).append("</t></is></c>")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        ZipOutputStream(file.outputStream()).use { zip ->
            fun entry(name: String, body: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(body.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
            entry("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
            entry("_rels/.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            entry("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Çalışmayan Kanallar" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            entry("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
            entry("xl/worksheets/sheet1.xml", rows)
        }
    }

    private fun xml(value: String) = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
}
