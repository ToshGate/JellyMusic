package com.jellymusic.player.util

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The app's log: same calls as [android.util.Log] (so logcat still gets everything), plus a
 * file in the app's private folder that the user can share from Definições when something
 * goes wrong (Android Auto, playback...). It can be switched off there. Anything that looks
 * like a token or an API key is blanked before it is written; nothing leaves the phone
 * unless the user shares the file.
 */
object AppLog {
    /** Written to the file only while this is true. */
    @Volatile
    var enabled: Boolean = true

    private const val MAX_BYTES = 1_000_000L
    private const val SELF = "AppLog"

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "AppLog").apply { isDaemon = true } }
    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    }
    private val secrets = Regex("(?i)(api_?key|token|x-emby-token|password|pw)(=|=\"|:\\s*)[^&\\s\"]+")

    private var dir: File? = null

    private val current: File? get() = dir?.let { File(it, "jellymusic.log") }
    private val previous: File? get() = dir?.let { File(it, "jellymusic.old.log") }

    fun init(context: Context, enabled: Boolean) {
        this.enabled = enabled
        dir = File(context.filesDir, "logs").apply { mkdirs() }
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Written on the spot: the process is about to die.
            runCatching { writeNow(format("E", "Crash", "Falha não tratada em '${thread.name}'", error)) }
            previousHandler?.uncaughtException(thread, error)
        }
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).let { "${it.versionName} (${it.longVersionCode})" }
        }.getOrDefault("?")
        i(SELF, "Processo iniciado: JellyMusic $version, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    }

    fun d(tag: String, msg: String, error: Throwable? = null) { Log.d(tag, msg, error); write("D", tag, msg, error) }
    fun i(tag: String, msg: String, error: Throwable? = null) { Log.i(tag, msg, error); write("I", tag, msg, error) }
    fun w(tag: String, msg: String, error: Throwable? = null) { Log.w(tag, msg, error); write("W", tag, msg, error) }
    fun e(tag: String, msg: String, error: Throwable? = null) { Log.e(tag, msg, error); write("E", tag, msg, error) }

    private fun format(level: String, tag: String, msg: String, error: Throwable?): String {
        val text = buildString {
            append(timeFormat.get()!!.format(Date())).append(' ').append(level).append('/').append(tag).append(": ").append(msg)
            if (error != null) append('\n').append(Log.getStackTraceString(error).trimEnd())
            append('\n')
        }
        return secrets.replace(text) { it.groupValues[1] + it.groupValues[2] + "***" }
    }

    private fun write(level: String, tag: String, msg: String, error: Throwable?) {
        if (!enabled || dir == null) return
        val line = format(level, tag, msg, error)
        executor.execute { runCatching { writeNow(line) } }
    }

    @Synchronized
    private fun writeNow(line: String) {
        val file = current ?: return
        if (file.length() > MAX_BYTES) {
            previous?.delete()
            file.renameTo(previous!!)
        }
        file.appendText(line)
    }

    /** Size of everything saved, in bytes. */
    fun sizeBytes(): Long = (current?.length() ?: 0L) + (previous?.length() ?: 0L)

    fun clear() {
        executor.execute {
            runCatching {
                synchronized(this) {
                    current?.delete()
                    previous?.delete()
                }
            }
        }
    }

    /** Copies the whole log into the phone's Downloads folder (Downloads/JellyMusic), where the
     * user can find it with any file manager. Returns the file name, or null on failure. */
    fun saveToDownloads(context: Context): String? {
        val source = exportFile() ?: return null
        val name = "jellymusic-registo-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".txt"
        return runCatching {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/JellyMusic")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
            resolver.openOutputStream(uri)!!.use { out -> source.inputStream().use { it.copyTo(out) } }
            name
        }.getOrNull()
    }

    /** One file with the older and the current log, ready to share; null when there is nothing. */
    @Synchronized
    fun exportFile(): File? {
        val folder = dir ?: return null
        if (sizeBytes() == 0L) return null
        val out = File(folder, "jellymusic-registo.txt")
        out.delete()
        previous?.takeIf { it.exists() }?.let { out.appendText(it.readText()) }
        current?.takeIf { it.exists() }?.let { out.appendText(it.readText()) }
        return out
    }
}
