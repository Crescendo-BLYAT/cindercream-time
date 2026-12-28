package com.crescendo.cindertime

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import org.json.JSONArray

// The pairing with the companion on a computer (pc/companion.py). When the computer is in reach, the phone
// fetches the records it lacks and keeps them; when it is not, the set plays on with what it has.

/** A computer to fetch from: the addresses it may be found at, and the secret that opens it. */
class Pairing(val urls: List<String>, val token: String)

private const val LARGEST = 20_000_000L

object Link {
    @Volatile private var busy = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("link", Context.MODE_PRIVATE)

    /** Reads a cindercream://pair link, or null if it is not a usable one. */
    fun read(uri: Uri?): Pairing? {
        if (uri?.scheme != "cindercream" || uri.host != "pair") return null
        val urls = uri.getQueryParameters("url").filter { it.startsWith("http://") && it.length < 100 }.take(4)
        val token = uri.getQueryParameter("token").orEmpty()
        return if (urls.isEmpty() || !token.matches(Regex("[A-Za-z0-9_-]{16,64}"))) null else Pairing(urls, token)
    }

    fun pairing(context: Context): Pairing? {
        val p = prefs(context)
        val urls = p.getString("urls", null)?.split(' ')?.filter { it.isNotEmpty() } ?: return null
        return Pairing(urls, p.getString("token", "")!!)
    }

    fun pair(context: Context, pairing: Pairing) {
        prefs(context).edit().putString("urls", pairing.urls.joinToString(" ")).putString("token", pairing.token).apply()
        fetch(context)
    }

    fun unpair(context: Context) = prefs(context).edit().clear().apply()

    /** Wi-Fi or a network that does not count its bytes: half a gigabyte must not come over mobile data. */
    private fun cheap(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val c = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) || c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun open(url: String, token: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 4000
        readTimeout = 20000
        instanceFollowRedirects = false
        setRequestProperty("Authorization", "Bearer $token")
    }

    /** Fetches what the computer has and the phone lacks, on its own thread. Quiet if the computer is away. */
    @Synchronized
    fun fetch(context: Context) {
        val app = context.applicationContext
        val pairing = pairing(app) ?: return
        if (busy) return
        busy = true
        thread(name = "fetch") {
            try { fetchFrom(app, pairing) } catch (e: Exception) { Log.i("Link", "the computer is out of reach: ${e.message}") } finally { busy = false }
        }
    }

    private fun fetchFrom(context: Context, pairing: Pairing) {
        if (!cheap(context)) return
        var listing: JSONArray? = null
        val base = pairing.urls.firstOrNull { url ->
            listing = runCatching {
                val c = open("$url/library", pairing.token)
                try { JSONArray(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
            }.getOrNull()
            listing != null
        } ?: return
        val list = listing!!
        val folder = Library.folder(context)
        // newest first, and no further than the cache is deep: older ones would only push these out again
        var room = CACHE_LIMIT
        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            val name = item.getString("file")
            val size = item.getLong("size")
            if (!isRecordName(name) || size !in 1..LARGEST) continue
            room -= size
            if (room < 0) break
            val file = File(folder, name)
            if (file.exists()) continue
            if (folder.usableSpace < 1_000_000_000L || Link.pairing(context)?.token != pairing.token || !cheap(context)) break
            val part = File(folder, "$name.part")
            val c = open("$base/record/$name", pairing.token)
            try {
                c.inputStream.use { from ->
                    part.outputStream().use { to ->
                        val chunk = ByteArray(65536)
                        var got = 0L
                        while (true) {
                            val n = from.read(chunk)
                            if (n < 0) break
                            got += n
                            check(got <= size) { "longer than it said" }
                            to.write(chunk, 0, n)
                        }
                        check(got == size) { "cut short" }
                    }
                }
                check(part.renameTo(file))
                Library.trim(context)
            } finally {
                part.delete()
                c.disconnect()
            }
        }
    }
}
