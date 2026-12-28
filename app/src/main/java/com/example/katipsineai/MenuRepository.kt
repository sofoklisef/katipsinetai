package com.example.katipsineai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object MenuRepository {

    // Αν αλλάξεις όνομα στο repository, άλλαξέ το και εδώ (HEAD = το κύριο branch)
    private const val MENU_URL =
        "https://raw.githubusercontent.com/sofoklisef/katipsinetai/HEAD/app/src/main/assets/menu.json"

    private const val CACHE_FILE = "menu_cache.json"

    /** Ό,τι υπάρχει ήδη στο κινητό: το πιο πρόσφατο από το κατεβασμένο και το ενσωματωμένο. */
    fun loadLocal(context: Context): List<WeekMenu> {
        val bundled = runCatching {
            parseWeeks(context.assets.open("menu.json").bufferedReader().use { it.readText() })
        }.getOrDefault(emptyList())

        val cached = runCatching {
            parseWeeks(File(context.filesDir, CACHE_FILE).readText())
        }.getOrDefault(emptyList())

        return if (lastWeekStart(cached) >= lastWeekStart(bundled)) cached else bundled
    }

    /** Κατεβάζει το νέο μενού. Επιστρέφει null αν δεν υπάρχει σύνδεση ή το αρχείο έχει λάθος. */
    suspend fun download(context: Context): List<WeekMenu>? = withContext(Dispatchers.IO) {
        try {
            val json = fetch(MENU_URL)
            val weeks = parseWeeks(json)
            if (weeks.isEmpty()) {
                null
            } else {
                File(context.filesDir, CACHE_FILE).writeText(json)
                weeks
            }
        } catch (e: Exception) {
            Log.w("MenuRepository", "Δεν κατέβηκε το μενού", e)
            null
        }
    }

    private fun fetch(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun lastWeekStart(weeks: List<WeekMenu>): Long =
        weeks.maxOfOrNull { parseDate(it.weekRange.substringBefore(" - ")).time } ?: Long.MIN_VALUE
}
