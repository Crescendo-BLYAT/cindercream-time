package com.crescendo.cindertime

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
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
import org.json.JSONObject

// The pairing with the companion on a computer (pc/companion.py). When the computer is in reach, the phone
// fetches the records it lacks and keeps them; when it is not, the set plays on with what it has.

/** A computer to fetch from: the addresses it may be found at, and the secret that opens it. */
class Pairing(val urls: List<String>, val token: String)

private const val LARGEST = 20_000_000L

object Link {
    @Volatile private var busy = false

    /** Whether the paired computer is there now; null until it has been asked. Watched only while the app is on screen. */
    var online by mutableStateOf<Boolean?>(null)
        private set

    /** Whether it is composing, or only handing out what it has. */
    var brewing by mutableStateOf(false)
        private set

    /** What the flask of the title shows. */
    val brew get() = if (online != true) Brew.AWAY else if (brewing) Brew.BREWING else Brew.RESTING

    @Volatile private var watching: Thread? = null
    @Volatile private var line: HttpURLConnection? = null

    /**
     * Holds a line to the computer, which says "still here" every 10 seconds: it going away or coming back shows by
     * itself, and it coming back is a good moment to fetch. No service runs for this; [unwatch] drops it.
     */
    @Synchronized
    fun watch(context: Context) {
        if (watching != null) return
        val app = context.applicationContext
        watching = thread(name = "watch", isDaemon = true) {
            val me = Thread.currentThread()
            while (watching === me) {
                val pairing = pairing(app)
                var wait = 5_000L
                if (pairing == null) online = null
                else {
                    var answered = false
                    var held = false
                    for (url in pairing.urls) {
                        if (watching !== me) break
                        try {
                            val c = open("$url/events", pairing.token)
                            c.readTimeout = 25_000
                            line = c
                            try {
                                val code = c.responseCode
                                answered = true
                                if (code == 200) c.inputStream.bufferedReader().forEachLine { said ->
                                    if (watching !== me) return@forEachLine
                                    held = true
                                    // computer apps before 1.0.1 say nothing of it, and only answer while they brew
                                    brewing = runCatching { JSONObject(said).optBoolean("brewing", true) }.getOrDefault(true)
                                    if (online != true) { online = true; fetch(app) }
                                } else {
                                    // it answers but has no such page (an older computer app): just look now and then
                                    online = code == 404
                                    brewing = true
                                    wait = 30_000L
                                }
                            } finally {
                                c.disconnect()
                            }
                        } catch (e: Exception) {
                            // off, asleep or out of reach
                        }
                        if (answered) break
                    }
                    // starting or stopping the brew breaks the line for a moment: only a call that fails means it is gone
                    if (held) wait = 2_000L
                    else if (watching === me && wait == 5_000L) online = false
                }
                try { Thread.sleep(wait) } catch (e: InterruptedException) { break }
            }
        }
    }

    @Synchronized
    fun unwatch() {
        val old = watching ?: return
        watching = null
        old.interrupt()
        val open = line
        thread { open?.disconnect() } // closing a socket is not for the UI thread
    }

    /** Lets go of the line, so the next one goes to the computer now paired. */
    private fun redial() {
        val open = line
        online = null
        thread { open?.disconnect() }
    }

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
        redial()
        fetch(context)
    }

    fun unpair(context: Context) {
        prefs(context).edit().clear().apply()
        redial()
    }

    /** Wi-Fi or a network that does not count its bytes: gigabytes must not come over mobile data. */
    private fun cheap(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val c = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) || c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /** A name of this device's own, so the computer can tell its listeners apart. */
    private fun device(context: Context): String {
        val p = context.applicationContext.getSharedPreferences("device", Context.MODE_PRIVATE)
        return p.getString("id", null) ?: java.util.UUID.randomUUID().toString().also { p.edit().putString("id", it).apply() }
    }

    private fun open(url: String, token: String, device: String = "") = (URL(url).openConnection() as HttpURLConnection).apply {
        if (device.isNotEmpty()) setRequestProperty("X-Device", device)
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
        // a record the line dropped in the middle of is thrown away, and asked for again from the start
        folder.listFiles().orEmpty().filter { it.name.endsWith(".part") }.forEach { it.delete() }
        val me = device(context)
        for (name in Library.played(context) - Library.told(context)) {
            val c = open("$base/played?file=$name", pairing.token, me)
            try { if (c.responseCode == 200) Library.told(context, name) } finally { c.disconnect() }
        }
        // what another paired device has played counts as played here too
        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            val name = item.getString("file")
            if (item.optBoolean("played") && isRecordName(name) && name !in Library.played(context)) {
                Library.heard(context, name)
                Library.told(context, name)
            }
        }
        val played = Library.played(context)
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
            // heard ones are not fetched again, unless the phone is short of its hundred
            if (file.exists() || (name in played && Library.names(context).size >= KEEP)) continue
            if (folder.usableSpace < 1_000_000_000L || Link.pairing(context)?.token != pairing.token || !cheap(context)) break
            val part = File(folder, "$name.part")
            val c = open("$base/record/$name", pairing.token, me)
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
        val listed = (0 until list.length()).map { list.getJSONObject(it).getString("file") }.toSet()
        val spare = Library.names(context).size - KEEP
        for (name in replaced(Library.cached(context).map { it.name }, listed, Library.played(context), spare)) Library.drop(context, name)
    }
}
