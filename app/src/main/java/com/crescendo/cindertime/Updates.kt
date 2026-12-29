package com.crescendo.cindertime

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

// Is there a newer release? The small version file in the repository is read first, GitHub's release list if
// that fails. Nothing is downloaded until its button on the update page is pressed. The phone and the computer
// both use this file; they differ only in which file of a release they take and how they start it.

/** One published version: what changed, and its installer if the release has one. */
class Release(val version: String, val date: String, val notes: String, val url: String?, val size: Long, val sha256: String?)

/** Where the last answer is kept between launches. */
interface Memory {
    fun get(name: String): String?
    fun put(name: String, value: String)
}

object Updates {
    private const val REPO = "Crescendo-BLYAT/cindercream-time"
    const val PAGE = "https://github.com/$REPO/releases/latest"
    private const val API = "https://api.github.com/repos/$REPO/releases"
    private const val VERSION_FILE = "https://raw.githubusercontent.com/$REPO/main/update.json"
    private const val DAY = 24 * 60 * 60 * 1000L

    /** The newer version that is out, or null while this one is up to date: what the banner shows. */
    var newest by mutableStateOf<String?>(null)
        private set

    private fun numbers(version: String) =
        Regex("""v?(\d+)\.(\d+)\.(\d+)""").matchEntire(version.trim())?.groupValues?.drop(1)?.map { it.toInt() }

    fun newer(latest: String, current: String): Boolean {
        val a = numbers(latest) ?: return false
        val b = numbers(current) ?: return false
        return a.indices.firstOrNull { a[it] != b[it] }?.let { a[it] > b[it] } ?: false
    }

    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
        setRequestProperty("Accept", "application/vnd.github+json, */*")
        setRequestProperty("User-Agent", "CinderCreamTime")
    }

    private fun get(url: String): String = connect(url).let { c ->
        try {
            check(c.responseCode == 200) { "GitHub answered ${c.responseCode}" }
            c.inputStream.use { it.readBytes().decodeToString() }
        } finally {
            c.disconnect()
        }
    }

    private fun downloadable(url: String) = connect(url).let { c ->
        try { c.requestMethod = "HEAD"; c.responseCode == 200 } finally { c.disconnect() }
    }

    /** A version only counts once its installer can really be downloaded: the file changes just before a release. */
    private fun latest(current: String, key: String, asset: (String) -> String): String? {
        try {
            val file = JSONObject(get(VERSION_FILE))
            val version = file.getString("version")
            if (!newer(version, current) || downloadable(file.getString(key))) return version
        } catch (e: Exception) {
            // ask the release list instead
        }
        return release(JSONObject(get("$API/latest")), asset).takeIf { it.url != null }?.version
    }

    /**
     * Asks GitHub if the last answer is a day old ([always] regardless), and remembers it. Not for the UI thread.
     * [key] names this platform's entry in update.json, [asset] its file in a release.
     */
    fun check(memory: Memory, current: String, key: String, asset: (String) -> String, always: Boolean = false): String? {
        val now = System.currentTimeMillis()
        val asked = memory.get("checked")?.toLongOrNull() ?: 0
        if (always || now - asked !in 0 until DAY) {
            try {
                latest(current, key, asset)?.let { memory.put("latest", it) }
                memory.put("checked", now.toString())
            } catch (e: Exception) {
                // no internet: say nothing and ask again next time
            }
        }
        newest = memory.get("latest")?.takeIf { newer(it, current) }
        return newest
    }

    /** Every release after [current] with a file for this machine, newest first: a release may be for the other app alone. Throws without internet. Not for the UI thread. */
    fun missed(current: String, asset: (String) -> String): List<Release> {
        val all = JSONArray(get("$API?per_page=50"))
        return (0 until all.length()).map { all.getJSONObject(it) }
            .filter { !it.optBoolean("draft") && !it.optBoolean("prerelease") && newer(it.getString("tag_name"), current) }
            .map { release(it, asset) }
            .let { found -> found.filter { it.url != null }.ifEmpty { found } }
            .sortedWith { a, b -> if (newer(a.version, b.version)) -1 else if (newer(b.version, a.version)) 1 else 0 }
    }

    private fun release(o: JSONObject, asset: (String) -> String): Release {
        val version = o.getString("tag_name").trim().removePrefix("v")
        val assets = o.getJSONArray("assets")
        val file = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name") == asset(version) }
        return Release(
            version, o.optString("published_at").take(10), if (o.isNull("body")) "" else o.getString("body"),
            file?.getString("browser_download_url"), file?.optLong("size") ?: 0,
            file?.optString("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
        )
    }
}

/** The download of the new version. It lives outside the page, so leaving or turning the screen doesn't stop it. */
object Download {
    enum class State { NONE, RUNNING, READY, FAILED }

    var state by mutableStateOf(State.NONE)
        private set
    var percent by mutableStateOf(0)
        private set

    /** What is already here for [r]: a finished download survives the app being closed. */
    fun look(file: File, r: Release) {
        if (state != State.RUNNING) state = if (file.isFile && file.length() == r.size) State.READY else State.NONE
    }

    /** Fetches [r] into [file], alone in its folder, and calls [done] on success. */
    fun start(file: File, r: Release, done: () -> Unit) {
        val url = r.url ?: return
        if (state == State.RUNNING) return
        state = State.RUNNING
        percent = 0
        thread {
            val ok = runCatching { fetch(url, file, r) }.isSuccess
            state = if (ok) State.READY else State.FAILED
            if (ok) done()
        }
    }

    private fun fetch(url: String, file: File, r: Release) {
        val folder = file.parentFile!!
        folder.deleteRecursively() // older versions, and half a download from before
        folder.mkdirs()
        val part = File(folder, "download.part")
        val hash = MessageDigest.getInstance("SHA-256")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        try {
            check(c.responseCode == 200) { "download answered ${c.responseCode}" }
            var got = 0L
            c.inputStream.use { from ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        hash.update(buffer, 0, n)
                        got += n
                        if (r.size > 0) percent = (got * 100 / r.size).toInt().coerceIn(0, 100)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        // a cut or altered file is never offered for installing
        check(r.size <= 0 || part.length() == r.size) { "the download is incomplete" }
        check(r.sha256 == null || hash.digest().joinToString("") { "%02x".format(it) }.equals(r.sha256, true)) { "the download is damaged" }
        check(part.renameTo(file)) { "could not save the download" }
    }
}
