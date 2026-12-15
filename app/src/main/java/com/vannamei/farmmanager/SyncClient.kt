package com.vannamei.farmmanager

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object SyncClient {
    data class Config(val endpoint: String, val token: String)

    fun config(context: Context): Config {
        val prefs = context.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
        return Config(prefs.getString("endpoint", "") ?: "", prefs.getString("token", "") ?: "")
    }

    fun saveConfig(context: Context, endpoint: String, token: String) {
        context.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE).edit()
            .putString("endpoint", endpoint.trim())
            .putString("token", token.trim())
            .apply()
    }

    fun sync(context: Context, db: FarmDb, onResult: (String) -> Unit = {}) {
        val cfg = config(context)
        if (cfg.endpoint.isBlank() || cfg.token.isBlank()) {
            onResult("Google Sheets belum dikonfigurasi")
            return
        }
        Thread {
            var connection: HttpURLConnection? = null
            val message = try {
                val payload = JSONObject().apply {
                    put("token", cfg.token)
                    put("synced_at", System.currentTimeMillis())
                    put("ponds", JSONArray().apply {
                        db.ponds().forEach { p ->
                            put(JSONObject().put("id", p.id).put("name", p.name).put("area", p.area).put("location", p.location))
                        }
                    })
                    put("cycles", JSONArray().apply {
                        db.cycles().forEach { c ->
                            put(JSONObject().put("id", c.id).put("pond_id", c.pondId).put("name", c.name)
                                .put("start_date", c.start).put("seed", c.seed).put("target", c.target).put("status", c.status))
                        }
                    })
                    put("logs", JSONArray().apply {
                        db.logs().forEach { l ->
                            put(JSONObject().put("id", l.id).put("cycle_id", l.cycleId).put("type", l.type)
                                .put("date", l.date).put("value", l.value).put("note", l.note))
                        }
                    })
                }
                connection = (URL(cfg.endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 20000
                    doOutput = true
                    instanceFollowRedirects = false
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                connection!!.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                var code = connection!!.responseCode
                var stream = if (code in 200..299) connection!!.inputStream else connection!!.errorStream
                var response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                // Apps Script ContentService commonly redirects POST responses to a one-time URL.
                if (code in 300..399) {
                    val redirect = connection!!.getHeaderField("Location")
                    connection!!.disconnect()
                    if (!redirect.isNullOrBlank()) {
                        val follow = (URL(redirect).openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 15000
                            readTimeout = 20000
                        }
                        code = follow.responseCode
                        val followStream = if (code in 200..299) follow.inputStream else follow.errorStream
                        response = followStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        follow.disconnect()
                    }
                }
                if (code in 200..299 && response.contains("\\"success\\"\\s*:\\s*true".toRegex())) {
                    "Sinkronisasi Google Sheets berhasil"
                } else {
                    "Sinkronisasi gagal (HTTP $code): ${response.take(180)}"
                }
            } catch (e: Exception) {
                "Sinkronisasi tertunda: ${e.message ?: "periksa koneksi"}"
            } finally {
                connection?.disconnect()
            }
            Handler(Looper.getMainLooper()).post { onResult(message) }
        }.start()
    }
}
