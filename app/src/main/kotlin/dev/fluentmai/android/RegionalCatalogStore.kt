package dev.fluentmai.android

import android.content.Context
import dev.fluentmai.android.core.importer.DxCatalogParser
import dev.fluentmai.android.core.importer.RegionalCatalog
import dev.fluentmai.android.core.model.Region
import java.io.File
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

internal class RegionalCatalogModel(application: android.app.Application) : androidx.lifecycle.AndroidViewModel(application) {
    val store = RegionalCatalogStore(application)
}

/** Shared metadata only. Never pass a player identifier, session or upload token to the catalog. */
internal class RegionalCatalogStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("dx_catalog", Context.MODE_PRIVATE)
    private fun asset(name: String) = app.assets.open("$name.json").bufferedReader().use { it.readText() }
    val parser by lazy { DxCatalogParser(asset("song_readings"), asset("dx_legacy")) }
    private val memory = mutableMapOf<Region, RegionalCatalog>()
    private fun cache(region: Region) = File(app.filesDir, "catalog-" + region.server + ".json")

    @Synchronized
    fun local(region: Region): RegionalCatalog = memory.getOrPut(region) {
        val file = cache(region)
        if (file.isFile) runCatching { checked(file.readText(), region, null) }.getOrNull()?.let { return@getOrPut it }
        checked(asset("dxdata_v1"), region, null)
    }

    fun refresh(region: Region): RegionalCatalog {
        val current = local(region)
        val file = cache(region)
        val connection = URL("https://miruku.dxrating.net/api/v1/dxdata").openConnection() as HttpsURLConnection
        try {
            connection.apply {
                connectTimeout = 6500
                readTimeout = 12000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "FluentMai/0.4.0-beta Android")
                if (file.exists()) prefs.getString(region.name, null)?.let { setRequestProperty("If-None-Match", it) }
            }
            if (connection.responseCode == 304) return current
            check(connection.responseCode == 200)
            val data = connection.inputStream.buffered().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(32768)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= 16 * 1024 * 1024)
                    output.write(buffer, 0, count)
                }
                output.toString("UTF-8")
            }
            val next = checked(data, region, current)
            synchronized(this) {
                if (memory[region] !== current) return local(region)
                val temp = File(file.path + ".tmp")
                temp.writeText(data)
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                prefs.edit().putString(region.name, connection.getHeaderField("ETag")).apply()
                memory[region] = next
            }
            return next
        } finally {
            connection.disconnect()
        }
    }

    private fun checked(json: String, region: Region, old: RegionalCatalog?): RegionalCatalog {
        val next = parser.parse(json, region)
        require(next.charts.size >= 5000 && next.charts.size >= (old?.charts?.size ?: 0) * 0.95)
        require(next.charts.count { it.levelValue != null } >= next.charts.size * 0.95)
        val stamp = Instant.parse(next.revision)
        require(stamp >= Instant.parse(old?.revision ?: "2026-12-29T00:00:00Z"))
        return next
    }
}
