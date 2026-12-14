package com.pylypchuk.simba.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.pylypchuk.simba.BuildConfig
import com.pylypchuk.simba.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** Помилка оновлення з текстом для користувача (рядок ресурсів і, можливо, технічна деталь). */
class UpdateError(val res: Int, val detail: String? = null) : Exception(detail)

/** Реліз Simba на GitHub. */
data class Release(
    val version: String,
    val tag: String,
    /** Опис релізу без розмітки Markdown; порожній, якщо там лише службове посилання. */
    val notes: String,
    val page: String,
    val apkUrl: String?,
    val apkSize: Long,
) {
    fun toJson(): String = JSONObject()
        .put("version", version).put("tag", tag).put("notes", notes).put("page", page)
        .put("apkUrl", apkUrl ?: "").put("apkSize", apkSize).toString()

    companion object {
        fun fromJson(s: String): Release? = runCatching {
            val o = JSONObject(s)
            Release(
                version = o.getString("version"), tag = o.optString("tag"), notes = o.optString("notes"),
                page = o.optString("page").ifBlank { AppUpdater.RELEASES }, apkUrl = o.optString("apkUrl").ifBlank { null },
                apkSize = o.optLong("apkSize"),
            )
        }.getOrNull()

        /** Відповідь GitHub API (`/releases/latest`). Версію беремо з тегу (1.4.3, v1.5.0…), інакше з назви. */
        fun fromGitHub(o: JSONObject): Release? {
            val tag = o.optString("tag_name")
            val version = versionOf(tag) ?: versionOf(o.optString("name")) ?: return null
            val assets = o.optJSONArray("assets")
            var apk: JSONObject? = null
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                // Якщо APK кілька, беремо той, що зветься Simba…
                if (apk == null || name.contains("simba", ignoreCase = true)) apk = a
            }
            return Release(
                version = version, tag = tag,
                notes = cleanNotes(if (o.isNull("body")) "" else o.optString("body")),
                page = o.optString("html_url").ifBlank { AppUpdater.RELEASES },
                apkUrl = apk?.optString("browser_download_url")?.ifBlank { null },
                apkSize = apk?.optLong("size") ?: 0L,
            )
        }
    }
}

sealed interface UpdateState {
    /** Ще не перевіряли (або тиха перевірка не вдалася). */
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val done: Long, val total: Long) : UpdateState
    /** APK завантажено й перевірено — лишилося встановити. */
    data class Ready(val release: Release, val file: File, val launchInstaller: Boolean = false) : UpdateState
    /** [release] не порожній, якщо зламалося завантаження чи встановлення, а не сама перевірка. */
    data class Failed(val error: UpdateError, val release: Release? = null) : UpdateState
}

/** Хто відкрив вікно оновлення: застосунок сам (чекаємо, поки людина буде в бібліотеці) чи вона. */
enum class UpdateDialog { NONE, AUTO, USER }

/** Запит одноразовий. Після скасування в Android перевірений файл лишається в налаштуваннях. */
internal fun handOffUpdate(
    request: UpdateState.Ready,
    state: MutableStateFlow<UpdateState>,
    dialog: MutableStateFlow<UpdateDialog>,
    launch: (File) -> Unit,
) {
    if (!request.launchInstaller || !state.compareAndSet(request, request.copy(launchInstaller = false))) return
    dialog.value = UpdateDialog.NONE
    if (!request.file.isFile) {
        state.value = UpdateState.Available(request.release)
        dialog.value = UpdateDialog.USER
        return
    }
    try {
        launch(request.file)
    } catch (_: Exception) {
        state.value = UpdateState.Failed(UpdateError(R.string.upd_err_installer), request.release)
        dialog.value = UpdateDialog.USER
    }
}

/**
 * Оновлення застосунку з релізів GitHub: перевірка нової версії, завантаження APK
 * і передача його системному встановлювачу. Стан живе тут, а не в екранах, тож
 * завантаження не переривається, коли людина йде з налаштувань.
 */
object AppUpdater {
    const val REPO = "unceaser/Simba"
    const val RELEASES = "https://github.com/$REPO/releases"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"

    /** Під час запусків — не частіше, ніж раз на 10 хвилин; поки застосунок відкритий — раз на добу. */
    private const val LAUNCH_GAP = 10 * 60_000L
    private const val DAY = 24 * 60 * 60_000L

    /** Встановлена версія (без суфіксів). */
    val current: String = versionOf(BuildConfig.VERSION_NAME) ?: BuildConfig.VERSION_NAME
    private val userAgent = "Simba/${BuildConfig.VERSION_NAME} (Android)"

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _auto = MutableStateFlow(true)
    /** Перевіряти самостійно: під час запуску й раз на добу, поки застосунок відкритий. */
    val auto: StateFlow<Boolean> = _auto.asStateFlow()

    private val _lastCheck = MutableStateFlow(0L)
    val lastCheck: StateFlow<Long> = _lastCheck.asStateFlow()

    private val _dialog = MutableStateFlow(UpdateDialog.NONE)
    val dialog: StateFlow<UpdateDialog> = _dialog.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    @Volatile private var call: Call? = null
    @Volatile private var cancelled = false

    private val busy get() = checkJob?.isActive == true || downloadJob?.isActive == true ||
        (_state.value as? UpdateState.Ready)?.launchInstaller == true

    fun init(ctx: Context) {
        app = ctx.applicationContext
        prefs = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
        _auto.value = prefs.getBoolean("auto", true)
        _lastCheck.value = prefs.getLong("lastCheck", 0L)
        val cached = prefs.getString("release", null)?.let { Release.fromJson(it) }
        val files = dir().listFiles().orEmpty()
        if (cached != null && newer(cached.version, current)) {
            // Про нову версію вже знаємо; можливо, її навіть завантажено
            val apk = apkFile(cached)
            files.filter { it != apk }.forEach { it.delete() }
            _state.value = if (apk.isFile && apk.length() > 0) UpdateState.Ready(cached, apk) else UpdateState.Available(cached)
        } else {
            // Оновилися (або нового нічого) — прибираємо старі APK
            files.forEach { it.delete() }
            if (cached != null) prefs.edit().remove("release").remove("pending").apply()
        }
    }

    /** Холодний запуск застосунку. */
    fun onLaunch() {
        if (_auto.value && System.currentTimeMillis() - _lastCheck.value >= LAUNCH_GAP) check(manual = false)
        else remind()
    }

    /** Повернення в застосунок: якщо він довго відкритий, раз на добу перевіряємо ще раз. */
    fun onResume() {
        if (_auto.value && !busy && System.currentTimeMillis() - _lastCheck.value >= DAY) check(manual = false)
    }

    fun setAuto(v: Boolean) {
        _auto.value = v
        prefs.edit().putBoolean("auto", v).apply()
        if (v && !busy && System.currentTimeMillis() - _lastCheck.value >= LAUNCH_GAP) check(manual = false)
    }

    /**
     * Перевірити нову версію. Тиха перевірка ([manual] = false) не показує помилок і пропонує
     * кожну нову версію лише раз; ручна — показує результат і відкриває вікно, якщо є що встановити.
     */
    fun check(manual: Boolean) {
        if (busy) return
        val before = _state.value
        if (manual) _state.value = UpdateState.Checking
        checkJob = scope.launch {
            try {
                val r = fetchLatest()
                val now = System.currentTimeMillis()
                _lastCheck.value = now
                prefs.edit().putLong("lastCheck", now).apply()
                if (r != null && newer(r.version, current)) {
                    prefs.edit().putString("release", r.toJson()).apply()
                    val apk = apkFile(r)
                    _state.value = if (apk.isFile && apk.length() > 0) UpdateState.Ready(r, apk) else UpdateState.Available(r)
                    if (manual) {
                        prefs.edit().putString("prompted", r.version).apply()
                        _dialog.value = UpdateDialog.USER
                    } else {
                        offer(r)
                    }
                } else {
                    prefs.edit().remove("release").apply()
                    _state.value = UpdateState.UpToDate
                }
            } catch (e: Throwable) {
                if (manual) {
                    _state.value = UpdateState.Failed(asError(e))
                } else {
                    _state.value = before
                    remind()
                }
            }
        }
    }

    /** Завантажити нову версію; якщо її вже завантажено — одразу до встановлення. */
    fun download() {
        val r = when (val s = _state.value) {
            is UpdateState.Available -> s.release
            is UpdateState.Failed -> s.release
            is UpdateState.Ready -> {
                requestInstall()
                return
            }
            else -> null
        } ?: return
        val url = r.apkUrl ?: run {
            // Для релізу без APK у вікні пропозиції є посилання на GitHub.
            _dialog.value = UpdateDialog.USER
            return
        }
        if (downloadJob?.isActive == true) return
        cancelled = false
        _dialog.value = UpdateDialog.USER
        prefs.edit().putString("pending", r.version).apply()
        _state.value = UpdateState.Downloading(r, 0, r.apkSize)
        downloadJob = scope.launch {
            val dir = dir()
            dir.listFiles().orEmpty().forEach { it.delete() }
            val part = File(dir, "Simba-${r.version}.apk.part")
            try {
                val c = client.newCall(Request.Builder().url(url).header("User-Agent", userAgent).build())
                call = c
                c.execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                    val body = resp.body
                    val total = body.contentLength().takeIf { it > 0 } ?: r.apkSize
                    var done = 0L
                    body.byteStream().use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var shown = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (done - shown >= 128 * 1024) {
                                    shown = done
                                    _state.value = UpdateState.Downloading(r, done, total)
                                }
                            }
                        }
                    }
                    if (total > 0 && done != total) throw IOException("Incomplete download: $done of $total")
                }
                val apk = apkFile(r)
                apk.delete()
                if (!part.renameTo(apk)) throw IOException("Can't save the file")
                try {
                    verify(apk)
                } catch (e: Throwable) {
                    apk.delete()
                    throw e
                }
                // Не показуємо проміжне вікно «Встановити», якщо дозвіл уже є.
                val ready = UpdateState.Ready(r, apk, launchInstaller = canInstall())
                withContext(Dispatchers.Main.immediate) {
                    if (!cancelled) _state.value = ready
                }
            } catch (e: Throwable) {
                part.delete()
                _state.value = if (cancelled) UpdateState.Available(r) else UpdateState.Failed(asError(e), r)
            } finally {
                call = null
            }
        }
    }

    fun cancelDownload() {
        cancelled = true
        // Натискання могло збігтися із завершенням перевірки APK.
        val ready = _state.value as? UpdateState.Ready
        if (ready?.launchInstaller == true) _state.compareAndSet(ready, ready.copy(launchInstaller = false))
        call?.cancel()
        downloadJob?.cancel()
        prefs.edit().remove("pending").apply()
        _dialog.value = UpdateDialog.NONE
    }

    /** Чи дозволено Simba встановлювати застосунки (Android 8+ питає про це окремо). */
    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()

    fun requestInstall() {
        val s = _state.value as? UpdateState.Ready ?: return
        _state.compareAndSet(s, s.copy(launchInstaller = true))
    }

    /** Викликається з активного екрана, коли вікно Simba вже закрито. */
    internal fun launchInstaller(request: UpdateState.Ready) = handOffUpdate(request, _state, _dialog) { file ->
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
    }

    /** "Пізніше": більше не пропонуємо цю версію самі; кнопка в налаштуваннях лишається. */
    fun later() {
        val r = when (val s = _state.value) {
            is UpdateState.Available -> s.release
            is UpdateState.Ready -> s.release
            is UpdateState.Failed -> s.release
            else -> null
        }
        val e = prefs.edit().remove("pending")
        if (r != null) e.putString("prompted", r.version)
        e.apply()
        _dialog.value = UpdateDialog.NONE
    }

    fun closeDialog() {
        _dialog.value = UpdateDialog.NONE
    }

    // ---------------------------------------------------------------------------------------------

    /** Нагадати про відоме оновлення: незавершене встановлення або ще не запропонована версія. */
    private fun remind() {
        when (val s = _state.value) {
            is UpdateState.Ready ->
                if (prefs.getString("pending", null) == s.release.version) _dialog.value = UpdateDialog.AUTO
                else offer(s.release)
            is UpdateState.Available -> offer(s.release)
            else -> Unit
        }
    }

    /** Кожну нову версію пропонуємо самі лише раз. */
    private fun offer(r: Release) {
        if (prefs.getString("prompted", null) == r.version) return
        prefs.edit().putString("prompted", r.version).apply()
        if (_dialog.value == UpdateDialog.NONE) _dialog.value = UpdateDialog.AUTO
    }

    private fun fetchLatest(): Release? {
        val req = Request.Builder().url(LATEST)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", userAgent)
            .build()
        client.newCall(req).execute().use { resp ->
            when {
                resp.code == 404 -> return null // релізів ще немає
                resp.code == 403 || resp.code == 429 -> throw UpdateError(R.string.upd_err_rate)
                !resp.isSuccessful -> throw IOException("HTTP ${resp.code}")
            }
            return Release.fromGitHub(JSONObject(resp.body.string()))
        }
    }

    /** Завантажене має бути саме Simba, не старішою за встановлену й підписаною тим самим ключем. */
    @Suppress("DEPRECATION")
    private fun verify(apk: File) {
        val pm = app.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(apk.path, flags) ?: throw UpdateError(R.string.upd_err_package)
        if (info.packageName != app.packageName) throw UpdateError(R.string.upd_err_package)
        val mine = pm.getPackageInfo(app.packageName, flags)
        if (versionCode(info) < versionCode(mine)) throw UpdateError(R.string.upd_err_older)
        // Новий APK може бути підписаний наступним ключем із ланцюжком ротації: тоді в його історії підписів
        // є й наш поточний ключ, і Android встановить оновлення. Інший ключ — Android однаково відмовить,
        // але так людина знатиме чому.
        val theirs = history(info)
        val ours = signers(mine)
        if (theirs.isNotEmpty() && ours.isNotEmpty() && !theirs.containsAll(ours)) throw UpdateError(R.string.upd_err_signature)
    }

    /** Усі ключі APK: поточний і попередні з ланцюжка ротації (до Android 9 — лише поточні). */
    @Suppress("DEPRECATION")
    private fun history(p: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT < 28) return signers(p)
        val si = p.signingInfo ?: return emptySet()
        val sigs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.orEmpty().map { s -> md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun versionCode(p: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(p: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.orEmpty().map { s -> md.digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private fun asError(e: Throwable): UpdateError = when (e) {
        is UpdateError -> e
        is UnknownHostException, is ConnectException, is SocketTimeoutException, is SSLException -> UpdateError(R.string.upd_err_network)
        else -> UpdateError(R.string.upd_err_other, e.message ?: e.javaClass.simpleName)
    }

    private fun dir() = File(app.cacheDir, "updates").apply { mkdirs() }
    private fun apkFile(r: Release) = File(dir(), "Simba-${r.version}.apk")
}

/** Номер версії з тегу чи назви: "1.4.3", "v1.5.0", "Simba 1.3" → "1.4.3", "1.5.0", "1.3". */
internal fun versionOf(s: String): String? = Regex("""\d+(?:\.\d+)*""").find(s)?.value

/** Чи [a] новіша за [b]: 1.10 > 1.9, 1.4.3 > 1.4, 1.3 == 1.3.0. */
internal fun newer(a: String, b: String): Boolean {
    val x = a.split('.').map { it.toIntOrNull() ?: 0 }
    val y = b.split('.').map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
        if (d != 0) return d > 0
    }
    return false
}

/** Опис релізу з GitHub — простим текстом: без заголовків, зірочок і службового "Full Changelog". */
internal fun cleanNotes(md: String): String = md.lines()
    .filterNot { it.trim().startsWith("**Full Changelog**", ignoreCase = true) }
    .map { line ->
        line.trim()
            .replace(Regex("""^#+\s*"""), "")
            .replace(Regex("""^[-*+]\s+"""), "• ")
            .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
            .replace(Regex("""__(.+?)__"""), "$1")
            .replace(Regex("""\[(.+?)\]\((.+?)\)"""), "$1")
            .replace(Regex("""`(.+?)`"""), "$1")
    }
    .joinToString("\n")
    .replace(Regex("""\n{3,}"""), "\n\n")
    .trim()
