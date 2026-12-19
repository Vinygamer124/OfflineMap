package app.offlinemap

import android.app.Activity
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Lưu lỗi crash (Java/Kotlin + native qua ApplicationExitInfo) để lần mở app sau hiện lên màn hình,
 * không cần cáp / logcat.
 */
object CrashReporter {
    private const val FILE = "last_crash.txt"
    private const val PREFS = "crash_reporter"
    private const val KEY_LAST_EXIT_TS = "last_exit_ts"

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            record(app, e, t.name)
            prev?.uncaughtException(t, e)
        }
    }

    fun record(ctx: Context, e: Throwable, thread: String = "main") {
        runCatching {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            File(ctx.filesDir, FILE).writeText(
                "[JAVA/KOTLIN CRASH] $time  thread=$thread\n" +
                    "Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABI ${Build.SUPPORTED_ABIS.joinToString()}\n\n$sw",
            )
        }
    }

    /** Báo cáo chờ hiển thị (null nếu không có). */
    fun pending(ctx: Context): String? {
        val parts = mutableListOf<String>()
        runCatching {
            val f = File(ctx.filesDir, FILE)
            if (f.exists()) parts += f.readText()
        }
        nativeExitReport(ctx)?.let { parts += it }
        return parts.takeIf { it.isNotEmpty() }?.joinToString("\n\n----------------\n\n")
    }

    fun clear(ctx: Context) {
        runCatching { File(ctx.filesDir, FILE).delete() }
    }

    private fun nativeExitReport(ctx: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
            val am = ctx.getSystemService(ActivityManager::class.java)
            val list = am.getHistoricalProcessExitReasons(null, 0, 5)
            val bad = list.filter {
                it.timestamp > lastTs && (
                    it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
                        it.reason == ApplicationExitInfo.REASON_CRASH ||
                        it.reason == ApplicationExitInfo.REASON_INITIALIZATION_FAILURE ||
                        it.reason == ApplicationExitInfo.REASON_ANR
                    )
            }
            if (list.isNotEmpty()) prefs.edit().putLong(KEY_LAST_EXIT_TS, list.maxOf { it.timestamp }).apply()
            if (bad.isEmpty()) return null
            val sb = StringBuilder()
            for (info in bad) {
                sb.append("[EXIT INFO] reason=").append(reasonName(info.reason))
                    .append(" status=").append(info.status)
                    .append(" desc=").append(info.description).append('\n')
                if (info.reason == ApplicationExitInfo.REASON_CRASH_NATIVE) {
                    val bytes = info.traceInputStream?.use { it.readBytes() }
                    if (bytes != null) sb.append(printableStrings(bytes)).append('\n')
                }
            }
            sb.toString()
        }.getOrNull()
    }

    private fun reasonName(r: Int) = when (r) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        else -> r.toString()
    }

    /** Tombstone native ở dạng protobuf: lấy các chuỗi đọc được (tên hàm, thư viện, abort message). */
    private fun printableStrings(data: ByteArray, minLen: Int = 5, maxChars: Int = 7000): String {
        val out = StringBuilder()
        val cur = StringBuilder()
        fun flush() {
            if (cur.length >= minLen) out.append(cur).append('\n')
            cur.setLength(0)
        }
        for (b in data) {
            val c = b.toInt() and 0xFF
            if (c in 32..126) cur.append(c.toChar()) else flush()
            if (out.length > maxChars) break
        }
        flush()
        return out.toString().take(maxChars)
    }

    /** Màn hình báo lỗi dựng bằng View thuần để vẫn chạy được khi phần còn lại hỏng. */
    fun show(activity: Activity, report: String, onContinue: () -> Unit) {
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 3, pad, pad)
        }
        root.addView(TextView(activity).apply {
            text = "App bị crash lần trước — gửi nội dung dưới đây cho mình"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
        })
        val tv = TextView(activity).apply {
            text = report
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        root.addView(
            ScrollView(activity).apply { addView(tv) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = pad; bottomMargin = pad },
        )
        val row = LinearLayout(activity).apply { gravity = Gravity.CENTER }
        fun btn(label: String, action: () -> Unit) = Button(activity).apply {
            text = label
            setOnClickListener { action() }
        }
        row.addView(btn("Sao chép") {
            activity.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("crash", report))
        })
        row.addView(btn("Chia sẻ") {
            val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, report) }
            activity.startActivity(Intent.createChooser(i, null))
        })
        row.addView(btn("Mở app") { clear(activity); onContinue() })
        root.addView(row)
        activity.setContentView(root)
    }
}
