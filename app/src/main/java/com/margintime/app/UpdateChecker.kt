package com.margintime.app

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

object UpdateChecker {

    private const val VERSION_JSON_URL =
        "https://github.com/Taznrul/MarginTime/releases/latest/download/version.json"
    private const val UPDATE_APK_FILENAME = "MarginTime-update.apk"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class UpdateInfo(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val changelog: String
    )

    fun checkForUpdate(activity: AppCompatActivity) {
        Toast.makeText(activity, "Memeriksa pembaruan MarginTime…", Toast.LENGTH_SHORT).show()

        executor.execute {
            try {
                val jsonText = fetchTextWithRedirects(VERSION_JSON_URL)
                val json = JSONObject(jsonText)
                val info = UpdateInfo(
                    versionCode = json.optInt("versionCode", 0),
                    versionName = json.optString("versionName", ""),
                    apkUrl = json.optString("apkUrl", ""),
                    changelog = json.optString("changelog", "Pembaruan terbaru MarginTime")
                )

                mainHandler.post {
                    if (activity.isFinishing || activity.isDestroyed) return@post

                    if (info.versionCode > BuildConfig.VERSION_CODE && info.apkUrl.isNotBlank()) {
                        showUpdateDialog(activity, info)
                    } else {
                        Toast.makeText(
                            activity,
                            "MarginTime sudah versi terbaru (v${BuildConfig.VERSION_NAME})",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (activity.isFinishing || activity.isDestroyed) return@post
                    Toast.makeText(
                        activity,
                        "Gagal memeriksa update. Pastikan koneksi internet aktif.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showUpdateDialog(activity: AppCompatActivity, info: UpdateInfo) {
        val displayVersion = if (info.versionName.isNotBlank()) {
            "v${info.versionName}"
        } else {
            "v1.0.${info.versionCode}"
        }

        val message = buildString {
            append("Versi baru tersedia: $displayVersion\n")
            append("Versi saat ini: v${BuildConfig.VERSION_NAME}\n\n")
            append("Catatan perubahan:\n")
            append(info.changelog)
        }

        AlertDialog.Builder(activity)
            .setTitle("Update MarginTime Tersedia")
            .setMessage(message)
            .setPositiveButton("Unduh & Update") { _, _ ->
                handleDownloadAndInstall(activity, info)
            }
            .setNegativeButton("Nanti", null)
            .show()
    }

    private fun handleDownloadAndInstall(activity: AppCompatActivity, info: UpdateInfo) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                activity,
                "Izinkan instalasi aplikasi dari sumber ini, lalu tekan Cek Update lagi.",
                Toast.LENGTH_LONG
            ).show()
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}")
                )
                activity.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(
                    activity,
                    "Pengaturan instalasi aplikasi tidak ditemukan di perangkat ini.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            return
        }

        startApkDownload(activity, info)
    }

    private fun startApkDownload(activity: AppCompatActivity, info: UpdateInfo) {
        val appContext = activity.applicationContext
        val downloadManager = appContext.getSystemService(DownloadManager::class.java)
        if (downloadManager == null) {
            Toast.makeText(activity, "DownloadManager tidak tersedia.", Toast.LENGTH_SHORT).show()
            return
        }

        val downloadsDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (downloadsDir == null) {
            Toast.makeText(activity, "Penyimpanan unduhan tidak tersedia.", Toast.LENGTH_SHORT).show()
            return
        }

        val apkFile = File(downloadsDir, UPDATE_APK_FILENAME)
        if (apkFile.exists()) {
            apkFile.delete()
        }

        val request = DownloadManager.Request(Uri.parse(info.apkUrl))
            .setTitle("Mengunduh MarginTime v${info.versionName}")
            .setDescription("Pembaruan aplikasi MarginTime")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(
                appContext,
                Environment.DIRECTORY_DOWNLOADS,
                UPDATE_APK_FILENAME
            )
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val downloadId = try {
            downloadManager.enqueue(request)
        } catch (_: Exception) {
            Toast.makeText(activity, "Gagal memulai unduhan APK.", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(
            activity,
            "Mengunduh pembaruan… Installer akan terbuka otomatis.",
            Toast.LENGTH_LONG
        ).show()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent?) {
                val completedId = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                if (completedId != downloadId) return

                try {
                    appContext.unregisterReceiver(this)
                } catch (_: Exception) {
                    // Abaikan jika receiver sudah dilepas.
                }

                if (isDownloadSuccessful(downloadManager, downloadId) && apkFile.exists()) {
                    launchApkInstaller(appContext, apkFile)
                } else {
                    mainHandler.post {
                        Toast.makeText(
                            appContext,
                            "Unduhan pembaruan gagal. Silakan coba lagi.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }

        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun isDownloadSuccessful(downloadManager: DownloadManager, downloadId: Long): Boolean {
        val query = DownloadManager.Query().setFilterById(downloadId)
        downloadManager.query(query)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                if (statusIndex >= 0) {
                    return cursor.getInt(statusIndex) == DownloadManager.STATUS_SUCCESSFUL
                }
            }
        }
        return false
    }

    private fun launchApkInstaller(context: Context, apkFile: File) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val apkUri = FileProvider.getUriForFile(context, authority, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        } catch (_: Exception) {
            mainHandler.post {
                Toast.makeText(
                    context,
                    "Gagal membuka installer APK.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun fetchTextWithRedirects(initialUrl: String): String {
        var currentUrl = initialUrl
        repeat(5) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MarginTime-Android/${BuildConfig.VERSION_NAME}")
            }

            try {
                val statusCode = connection.responseCode
                if (statusCode in 300..399) {
                    val nextLocation = connection.getHeaderField("Location")
                        ?: throw IllegalStateException("Redirect tanpa header Location")
                    currentUrl = nextLocation
                } else if (statusCode in 200..299) {
                    return connection.inputStream.bufferedReader().use { it.readText() }
                } else {
                    throw IllegalStateException("HTTP $statusCode")
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("Terlalu banyak redirect")
    }
}
