package com.crescendo.cindertime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import kotlin.concurrent.thread

// The phone's side of updating: which file it takes, the daily look in the background, and Android's install box.

fun apkName(version: String) = "CinderCreamTime-$version.apk"

fun Context.versionName(): String = packageManager.getPackageInfo(packageName, 0).versionName ?: ""

private fun Context.updateMemory() = object : Memory {
    private val p = applicationContext.getSharedPreferences("updates", Context.MODE_PRIVATE)
    override fun get(name: String) = p.getString(name, null)
    override fun put(name: String, value: String) { p.edit().putString(name, value).apply() }
}

/** Not for the UI thread. Google Play does its own updating, so its build never looks. */
fun Context.lookForUpdate(always: Boolean = false) =
    if (BuildConfig.PLAY_STORE) null else Updates.check(updateMemory(), versionName(), "apk", ::apkName, always)

fun Context.apkFile(version: String) = File(File(cacheDir, "updates"), apkName(version))

/** Opens Android's own "update this app?" box, asking first to be allowed to. */
fun Context.installApk(version: String) {
    if (!packageManager.canRequestPackageInstalls()) {
        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        return
    }
    val apk = FileProvider.getUriForFile(this, "$packageName.updates", apkFile(version))
    startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(apk, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Once a day, even with the app closed. */
class UpdateJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            lookForUpdate(always = true)?.let { tell(it) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = false

    /** Each release is announced once. */
    private fun tell(version: String) {
        val memory = updateMemory()
        if (memory.get("told") == version) return
        val manager = getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        memory.put("told", version)
        manager.createNotificationChannel(NotificationChannel("updates", "New versions", NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(this, MainActivity::class.java).setAction(SHOW_UPDATE).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        manager.notify(
            2, Notification.Builder(this, "updates").setSmallIcon(R.drawable.ic_note)
                .setContentTitle("Version $version is out").setContentText("Tap to update Cinder&Cream Time.")
                .setContentIntent(PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build(),
        )
    }

    companion object {
        fun schedule(context: Context) {
            if (BuildConfig.PLAY_STORE) return
            val jobs = context.getSystemService(JobScheduler::class.java)
            if (jobs.getPendingJob(1) != null) return
            jobs.schedule(
                JobInfo.Builder(1, ComponentName(context, UpdateJob::class.java)).setPeriodic(24 * 60 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build(),
            )
        }
    }
}

const val SHOW_UPDATE = "com.crescendo.cindertime.SHOW_UPDATE"
