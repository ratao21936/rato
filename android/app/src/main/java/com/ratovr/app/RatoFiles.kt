package com.ratovr.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Pasta /storage/emulated/0/RatoVR (logs e config). Sem permissão, usa a pasta privada do app. */
object RatoFiles {
    fun hasAccess(c: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    fun root(c: Context): File {
        val base = if (hasAccess(c)) File(Environment.getExternalStorageDirectory(), "RatoVR")
                   else File(c.getExternalFilesDir(null) ?: c.filesDir, "RatoVR")
        File(base, "logs").mkdirs()
        File(base, "config").mkdirs()
        return base
    }

    private fun now(pattern: String) = SimpleDateFormat(pattern, Locale.US).format(Date())

    fun log(c: Context, message: String) {
        try {
            File(root(c), "logs/ratovr-${now("yyyy-MM-dd")}.txt").appendText("${now("HH:mm:ss")} $message\n")
        } catch (_: Exception) {}
    }

    fun prepare(c: Context) {
        try {
            val base = root(c)
            File(base, "LEIA-ME.txt").writeText("RatoVR\nlogs/   registros e falhas\nconfig/ cópia das suas escolhas (somente leitura para o app)\n")
            File(base, "logs").listFiles()?.sortedByDescending { it.lastModified() }?.drop(20)?.forEach { it.delete() }
            val text = listOf("solo", "ratovr_ctl", "vrroom").joinToString("\n\n") { name ->
                "[$name]\n" + c.getSharedPreferences(name, Context.MODE_PRIVATE).all.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=${it.value}" }
            }
            File(base, "config/ajustes.txt").writeText(text)
        } catch (_: Exception) {}
    }

    /** Salva o logcat deste app. Devolve o caminho ou null. */
    fun saveReport(c: Context): String? = try {
        val file = File(root(c), "logs/relatorio-${now("yyyyMMdd-HHmmss")}.txt")
        file.writeText("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n\n")
        val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "3000"))
        process.inputStream.use { input -> java.io.FileOutputStream(file, true).use { input.copyTo(it) } }
        file.absolutePath
    } catch (_: Exception) { null }

    fun installCrashHandler(c: Context) {
        val app = c.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log(app, "FALHA em ${thread.name}:\n${error.stackTraceToString()}")
            previous?.uncaughtException(thread, error)
        }
    }
}
