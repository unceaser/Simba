@file:OptIn(ExperimentalSerializationApi::class)

package com.pylypchuk.simba.manga

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import com.pylypchuk.simba.Graph
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.protobuf.ProtoNumber
import okio.Buffer
import okio.GzipSource
import okio.buffer
import java.io.File
import java.io.IOException
import java.security.MessageDigest

// ---------------------------------------------------------------------------------------------
// Моделі
// ---------------------------------------------------------------------------------------------

/** Репозиторій розширень.[signingKey] — SHA-256 сертифіката, яким підписані його APK. */
@Serializable
data class ExtStore(
    val indexUrl: String,
    val name: String,
    val badge: String,
    val signingKey: String,
    val website: String = "",
    val legacy: Boolean = false,
    val listUrl: String? = null,
)

@Serializable
data class SourceInfo(val id: Long, val name: String, val lang: String, val baseUrl: String = "")

/** Розширення, доступне в репозиторії. */
@Serializable
data class AvailableExt(
    val name: String,
    val pkg: String,
    val apkUrl: String,
    val iconUrl: String,
    val lib: Double,
    val versionCode: Long,
    val versionName: String,
    val lang: String,
    val nsfw: Boolean,
    val sources: List<SourceInfo>,
    val storeUrl: String,
)

/** Встановлене розширення. */
data class InstalledExt(
    val name: String,
    val pkg: String,
    val versionName: String,
    val versionCode: Long,
    val lang: String,
    val nsfw: Boolean,
    val icon: Bitmap?,
    val signature: String?,
    val status: Status,
    val sources: List<CatalogueSource> = emptyList(),
) {
    sealed interface Status {
        data object Loaded : Status
        /** Підпис не збігається з жодним доданим репозиторієм — потрібна явна довіра користувача. */
        data object Untrusted : Status
        data class Unsupported(val lib: Double?) : Status
        data class Failed(val message: String) : Status
    }
}

// ---------------------------------------------------------------------------------------------
// Формати індексу (з Mihon, Apache-2.0)
// ---------------------------------------------------------------------------------------------

@Serializable
private data class LegacyRepo(
    @SerialName("index_v2") val indexV2: String? = null,
    val meta: Meta,
) {
    @Serializable
    data class Meta(val name: String, val shortName: String? = null, val website: String = "", val signingKeyFingerprint: String)
}

@Serializable
private data class LegacyExt(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val code: Long,
    val version: String,
    val nsfw: Int = 0,
    val sources: List<Src>? = null,
) {
    @Serializable
    data class Src(val id: Long, val lang: String, val name: String, val baseUrl: String = "")
}

@Serializable
private data class PbStore(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val badgeLabel: String = "",
    @ProtoNumber(3) val signingKey: String,
    @ProtoNumber(4) val contact: Contact? = null,
    @ProtoNumber(5) val iconUrl: String? = null,
    @ProtoNumber(101) val extensionList: PbList? = null,
    @ProtoNumber(102) val extensionListUrl: String? = null,
) {
    @Serializable
    data class Contact(@ProtoNumber(1) val website: String = "", @ProtoNumber(2) val discord: String? = null)
}

@Serializable
private data class PbList(@ProtoNumber(1) val extensions: List<PbExt> = emptyList())

@Serializable
private data class PbExt(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val packageName: String,
    @ProtoNumber(3) val resources: PbRes,
    @ProtoNumber(4) val extensionLib: String,
    @ProtoNumber(5) val versionCode: Long,
    @ProtoNumber(6) val versionName: String,
    @ProtoNumber(7) val contentWarning: PbWarning = PbWarning.UNSPECIFIED,
    @ProtoNumber(8) val sources: List<PbSource> = emptyList(),
)

@Serializable
private data class PbRes(@ProtoNumber(1) val apkUrl: String, @ProtoNumber(2) val iconUrl: String = "")

@Serializable
private data class PbSource(
    @ProtoNumber(1) val id: Long,
    @ProtoNumber(2) val name: String,
    @ProtoNumber(3) val language: String,
    @ProtoNumber(4) val homeUrl: String = "",
    @ProtoNumber(5) val mirrorUrls: List<String> = emptyList(),
    @ProtoNumber(7) val message: String? = null,
)

@Suppress("unused")
@Serializable
private enum class PbWarning {
    @ProtoNumber(0) @JsonNames("CONTENT_WARNING_UNSPECIFIED") UNSPECIFIED,
    @ProtoNumber(1) @JsonNames("CONTENT_WARNING_SAFE") SAFE,
    @ProtoNumber(2) @JsonNames("CONTENT_WARNING_MIXED") MIXED,
    @ProtoNumber(3) @JsonNames("CONTENT_WARNING_NSFW") NSFW,
}

private fun PbList.toAvailable(store: ExtStore) = extensions.map { e ->
    val langs = e.sources.map { it.language }.toSet()
    AvailableExt(
        name = e.name.substringAfter("Tachiyomi: "),
        pkg = e.packageName,
        apkUrl = e.resources.apkUrl,
        iconUrl = e.resources.iconUrl,
        lib = e.extensionLib.toDoubleOrNull() ?: 0.0,
        versionCode = e.versionCode,
        versionName = e.versionName,
        lang = if (langs.size == 1) langs.first() else "all",
        nsfw = e.contentWarning == PbWarning.NSFW,
        sources = e.sources.map { SourceInfo(it.id, it.name, it.language, it.homeUrl) },
        storeUrl = store.indexUrl,
    )
}

// ---------------------------------------------------------------------------------------------
// Менеджер
// ---------------------------------------------------------------------------------------------

/**
 * Репозиторії, каталог і встановлення розширень. Розширення зберігаються приватно
 * (`files/exts/<пакет>.ext`, лише для читання) і вантажаться в Simba без встановлення в систему,
 * так само як "приватні розширення" Mihon.
 */
object Extensions {
    private const val FEATURE = "tachiyomi.extension"
    private const val META_CLASS = "tachiyomi.extension.class"
    private const val META_NSFW = "tachiyomi.extension.nsfw"
    private const val META_NAME = "tachiyomix.name"
    private const val META_LIB = "tachiyomix.extensionLib"
    private const val META_WARNING = "tachiyomix.contentWarning"
    val SUPPORTED_LIBS = listOf(1.4, 1.6)

    @Suppress("DEPRECATION")
    private val FLAGS = PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA or
        PackageManager.GET_SIGNATURES or
        (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)

    private val ctx: Context get() = MangaRuntime.app
    private val dir get() = File(ctx.filesDir, "exts").apply { mkdirs() }
    private val dataDir get() = File(ctx.filesDir, "manga").apply { mkdirs() }
    private val prefs get() = ctx.getSharedPreferences("manga_ext", Context.MODE_PRIVATE)

    private val _stores = MutableStateFlow<List<ExtStore>>(emptyList())
    val stores: StateFlow<List<ExtStore>> = _stores.asStateFlow()

    private val _available = MutableStateFlow<List<AvailableExt>>(emptyList())
    val available: StateFlow<List<AvailableExt>> = _available.asStateFlow()

    private val _installed = MutableStateFlow<List<InstalledExt>>(emptyList())
    val installed: StateFlow<List<InstalledExt>> = _installed.asStateFlow()

    /** Пакети, що зараз завантажуються/встановлюються. */
    private val _busy = MutableStateFlow<Set<String>>(emptySet())
    val busy: StateFlow<Set<String>> = _busy.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** Встановлені розширення вже прочитано (джерела готові). */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val lock = Mutex()

    fun source(id: Long): CatalogueSource? =
        _installed.value.firstNotNullOfOrNull { e -> e.sources.firstOrNull { it.id == id } }

    fun extensionOf(sourceId: Long): InstalledExt? = _installed.value.firstOrNull { e -> e.sources.any { it.id == sourceId } }

    // ---- старт ----

    suspend fun init() = withContext(Dispatchers.IO) {
        _stores.value = readJson(File(dataDir, "stores.json")) ?: emptyList()
        _available.value = readJson(File(dataDir, "available.json")) ?: emptyList()
        loadAll()
    }

    private inline fun <reified T> readJson(f: File): T? =
        runCatching { if (f.isFile) MangaRuntime.json.decodeFromString<T>(f.readText()) else null }.getOrNull()

    private inline fun <reified T> writeJson(f: File, v: T) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(MangaRuntime.json.encodeToString(v))
        tmp.renameTo(f)
    }

    // ---- репозиторії ----

    /**
     * Перетворює те, що вставив користувач, на адресу індексу. Підтримує:
     * `https://github.com/<власник>/<репозиторій>`, `.../repo.json`, `.../index.min.json`,
     * сирі посилання raw.githubusercontent.com і просто адресу каталогу репозиторію.
     */
    fun normalizeRepoUrl(input: String): List<String> {
        var u = input.trim().removeSuffix("/")
        if (!u.startsWith("http")) u = "https://$u"
        val gh = Regex("^https?://github\\.com/([^/]+)/([^/]+?)(?:\\.git)?(?:/(?:tree|blob)/([^/]+)(/.*)?)?$").find(u)
        if (gh != null) {
            val (owner, repo, branch, rest) = gh.destructured
            if (branch.isNotEmpty()) {
                u = "https://raw.githubusercontent.com/$owner/$repo/$branch${rest}"
            } else {
                return listOf(
                    "https://raw.githubusercontent.com/$owner/$repo/repo/repo.json",
                    "https://raw.githubusercontent.com/$owner/$repo/repo/index.min.json",
                    "https://raw.githubusercontent.com/$owner/$repo/main/repo.json",
                    "https://raw.githubusercontent.com/$owner/$repo/master/repo.json",
                )
            }
        }
        return when {
            u.endsWith(".json") || u.endsWith(".pb") -> listOf(u)
            else -> listOf("$u/repo.json", "$u/index.min.json", u)
        }
    }

    /** Додає репозиторій. Повертає його або помилку з поясненням. */
    suspend fun addStore(input: String): Result<ExtStore> = withContext(Dispatchers.IO) {
        var last: Throwable? = null
        for (url in normalizeRepoUrl(input)) {
            val r = runCatching { fetchStore(url) }
            val store = r.getOrNull()
            if (store != null) {
                lock.withLock {
                    _stores.value = _stores.value.filterNot { it.indexUrl == store.indexUrl || it.signingKey == store.signingKey } + store
                    writeJson(File(dataDir, "stores.json"), _stores.value)
                }
                refresh()
                // Довіра залежить від репозиторіїв — перечитуємо встановлені
                loadAll()
                return@withContext Result.success(store)
            }
            last = r.exceptionOrNull()
        }
        Result.failure(last ?: IOException("Not a repository"))
    }

    suspend fun removeStore(store: ExtStore) = withContext(Dispatchers.IO) {
        lock.withLock {
            _stores.value = _stores.value.filterNot { it.indexUrl == store.indexUrl }
            writeJson(File(dataDir, "stores.json"), _stores.value)
            _available.value = _available.value.filterNot { it.storeUrl == store.indexUrl }
            writeJson(File(dataDir, "available.json"), _available.value)
        }
        loadAll()
    }

    private suspend fun get(url: String): ByteArray {
        val resp = MangaRuntime.network.client.newCall(GET(url)).awaitSuccess()
        val bytes = resp.body.use { it.bytes() }
        // Індекс може бути стиснутий gzip
        return if (bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            GzipSource(Buffer().write(bytes)).buffer().use { it.readByteArray() }
        } else {
            bytes
        }
    }

    private suspend fun fetchStore(indexUrl: String): ExtStore {
        val bytes = get(indexUrl)
        val first = bytes.firstOrNull { !it.toInt().toChar().isWhitespace() }
        return when (first) {
            '['.code.toByte() -> {
                // Старий індекс-список: метадані лежать поруч у repo.json
                require(indexUrl.endsWith("/index.min.json")) { "Unsupported repository format" }
                val repoUrl = indexUrl.replace("/index.min.json", "/repo.json")
                fetchStore(repoUrl)
            }
            '{'.code.toByte() -> {
                val text = bytes.decodeToString()
                val repo = runCatching { MangaRuntime.json.decodeFromString<LegacyRepo>(text) }.getOrNull()
                if (repo != null) {
                    if (repo.indexV2 != null) {
                        runCatching { return fetchStore(repo.indexV2) }
                    }
                    ExtStore(
                        indexUrl = indexUrl,
                        name = repo.meta.name,
                        badge = repo.meta.shortName ?: repo.meta.name,
                        signingKey = repo.meta.signingKeyFingerprint,
                        website = repo.meta.website,
                        legacy = true,
                    )
                } else {
                    MangaRuntime.json.decodeFromString<PbStore>(text).toStore(indexUrl)
                }
            }
            else -> MangaRuntime.protoBuf.decodeFromByteArray<PbStore>(bytes).toStore(indexUrl)
        }
    }

    private fun PbStore.toStore(indexUrl: String) = ExtStore(
        indexUrl = indexUrl,
        name = name,
        badge = badgeLabel.ifBlank { name },
        signingKey = signingKey,
        website = contact?.website.orEmpty(),
        legacy = false,
        listUrl = extensionListUrl,
    )

    private suspend fun fetchExtensions(store: ExtStore): List<AvailableExt> {
        return when {
            store.listUrl != null -> {
                val b = get(store.listUrl)
                val list = if (b.firstOrNull() == '{'.code.toByte()) {
                    MangaRuntime.json.decodeFromString<PbList>(b.decodeToString())
                } else {
                    MangaRuntime.protoBuf.decodeFromByteArray<PbList>(b)
                }
                list.toAvailable(store)
            }
            !store.legacy -> {
                val b = get(store.indexUrl)
                val s = if (b.firstOrNull() == '{'.code.toByte()) {
                    MangaRuntime.json.decodeFromString<PbStore>(b.decodeToString())
                } else {
                    MangaRuntime.protoBuf.decodeFromByteArray<PbStore>(b)
                }
                (s.extensionList ?: s.extensionListUrl?.let { u ->
                    MangaRuntime.protoBuf.decodeFromByteArray<PbList>(get(u))
                } ?: PbList()).toAvailable(store)
            }
            else -> {
                val base = store.indexUrl.removeSuffix("/repo.json")
                val list = MangaRuntime.json.decodeFromString<List<LegacyExt>>(get("$base/index.min.json").decodeToString())
                list.map { e ->
                    AvailableExt(
                        name = e.name.substringAfter("Tachiyomi: "),
                        pkg = e.pkg,
                        apkUrl = "$base/apk/${e.apk}",
                        iconUrl = "$base/icon/${e.pkg}.png",
                        lib = e.version.substringBeforeLast('.').toDoubleOrNull() ?: 0.0,
                        versionCode = e.code,
                        versionName = e.version,
                        lang = e.lang,
                        nsfw = e.nsfw == 1,
                        sources = e.sources.orEmpty().map { SourceInfo(it.id, it.name, it.lang, it.baseUrl) },
                        storeUrl = store.indexUrl,
                    )
                }
            }
        }
    }

    /** Оновлює каталог з усіх репозиторіїв. Повертає помилки за назвою репозиторію. */
    suspend fun refresh(): Map<String, Throwable> = withContext(Dispatchers.IO) {
        _refreshing.value = true
        try {
            val stores = _stores.value
            val results = stores.map { s -> async { s to runCatching { fetchExtensions(s) } } }.awaitAll()
            val errors = results.mapNotNull { (s, r) -> r.exceptionOrNull()?.let { s.name to it } }.toMap()
            lock.withLock {
                val fresh = results.flatMap { (s, r) ->
                    r.getOrNull() ?: _available.value.filter { it.storeUrl == s.indexUrl }
                }.distinctBy { it.pkg }
                _available.value = fresh
                writeJson(File(dataDir, "available.json"), fresh)
            }
            errors
        } finally {
            _refreshing.value = false
        }
    }

    // ---- встановлення ----

    data class UpdateProgress(val current: AvailableExt, val index: Int, val total: Int)
    data class UpdateResult(val total: Int, val failed: Int)

    private val _updating = MutableStateFlow<UpdateProgress?>(null)
    val updating = _updating.asStateFlow()
    private val results = Channel<UpdateResult>(Channel.CONFLATED)
    val updateResults = results.receiveAsFlow()

    fun updatesFor(installed: List<InstalledExt>, available: List<AvailableExt>): Map<String, AvailableExt> {
        val byPkg = available.associateBy { it.pkg }
        return installed.mapNotNull { old ->
            byPkg[old.pkg]?.takeIf { it.versionCode > old.versionCode && it.lib in SUPPORTED_LIBS }
        }.associateBy { it.pkg }
    }

    fun updateAll() {
        val updates = updatesFor(_installed.value, _available.value)
        // Резервуємо всю чергу одразу, щоб повторний дотик або імпорт не перезаписали той самий файл.
        if (updates.isEmpty() || !_busy.compareAndSet(emptySet(), updates.keys)) return
        Graph.io.launch {
            var failed = 0
            try {
                updates.values.forEachIndexed { index, ext ->
                    _updating.value = UpdateProgress(ext, index + 1, updates.size)
                    if (installReserved(ext, updateOnly = true).isFailure) failed++
                }
            } finally {
                _updating.value = null
                _busy.update { it - updates.keys }
            }
            results.trySend(UpdateResult(updates.size, failed))
        }
    }

    suspend fun install(ext: AvailableExt): Result<Unit> = withContext(Dispatchers.IO) {
        if (ext.pkg in _busy.getAndUpdate { it + ext.pkg }) {
            return@withContext Result.failure(IOException("Installation already in progress"))
        }
        try {
            val isUpdate = _installed.value.any { it.pkg == ext.pkg && it.versionCode < ext.versionCode }
            installReserved(ext, updateOnly = isUpdate)
        } finally {
            _busy.update { it - ext.pkg }
        }
    }

    private suspend fun installReserved(ext: AvailableExt, updateOnly: Boolean): Result<Unit> =
        runCatching {
            val store = _stores.value.firstOrNull { it.indexUrl == ext.storeUrl }
                ?: error("Repository was removed")
            val tmpDir = File(ctx.cacheDir, "ext_dl").apply { mkdirs() }
            val tmp = File(tmpDir, "${ext.pkg}.apk")
            try {
                val resp = MangaRuntime.network.client.newCall(GET(ext.apkUrl)).awaitSuccess()
                resp.body.use { body -> tmp.outputStream().use { body.byteStream().copyTo(it) } }
                val info = ctx.packageManager.getPackageArchiveInfo(tmp.absolutePath, FLAGS)
                    ?: error("Invalid APK")
                check(isExtension(info)) { "Not an extension" }
                check(info.packageName == ext.pkg) { "Package mismatch" }
                if (updateOnly) {
                    check(PackageInfoCompat.getLongVersionCode(info) == ext.versionCode) { "Version mismatch" }
                    check(extensionLib(info) in SUPPORTED_LIBS) { "Unsupported extension" }
                    check(_stores.value.contains(store)) { "Repository was removed" }
                }
                val sigs = signatures(info)
                check(!sigs.isNullOrEmpty()) { "APK is not signed" }
                // Перевіряємо, що APK справді від цього репозиторію
                check(store.signingKey in sigs) { "Signature does not match the repository" }
                val target = File(dir, "${ext.pkg}.ext")
                if (updateOnly) check(target.isFile) { "Extension was removed" }
                if (target.isFile) {
                    val cur = ctx.packageManager.getPackageArchiveInfo(target.absolutePath, FLAGS)
                    if (updateOnly) {
                        check(cur != null && PackageInfoCompat.getLongVersionCode(cur) < ext.versionCode) {
                            "Installed version changed"
                        }
                    }
                    val curSigs = cur?.let { signatures(it) }.orEmpty()
                    check(curSigs.isEmpty() || sigs.containsAll(curSigs)) { "Signed with a different key than the installed one" }
                }
                // Залишаємо старий файл до успішного завантаження класів нової версії.
                val staged = File(dir, "${ext.pkg}.ext.part")
                staged.delete()
                tmp.copyTo(staged, overwrite = true)
                check(staged.setReadOnly()) { "Unable to protect extension" }
                val backup = File(dir, "${ext.pkg}.bak")
                if (updateOnly) {
                    backup.delete()
                    target.copyTo(backup)
                    check(backup.setReadOnly()) { "Unable to protect backup" }
                }
                try {
                    android.system.Os.rename(staged.path, target.path)
                    loadOne(ext.pkg, requireLoaded = updateOnly)
                } catch (e: Throwable) {
                    if (updateOnly) android.system.Os.rename(backup.path, target.path)
                    throw e
                } finally {
                    staged.delete()
                }
                if (updateOnly) backup.delete()
            } finally {
                tmp.delete()
            }
        }

    /**
     * Встановлює розширення з APK-файлу на телефоні (як "приватне розширення" у Mihon).
     * Підпис не перевіряємо проти репозиторіїв: якщо ключ не з доданого репозиторію, розширення
     * лишається "недовіреним", доки людина явно не натисне "Довіряти". Уже встановлене розширення
     * з тим самим пакетом замінюється; якщо нове не завантажиться, повертаємо попереднє.
     */
    suspend fun installFromFile(uri: android.net.Uri): Result<InstalledExt> = withContext(Dispatchers.IO) {
        runCatching {
            val tmpDir = File(ctx.cacheDir, "ext_dl").apply { mkdirs() }
            val tmp = File(tmpDir, "local-${System.nanoTime()}.apk")
            try {
                ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    ?: error("Unable to read the file")
                val info = ctx.packageManager.getPackageArchiveInfo(tmp.absolutePath, FLAGS) ?: error("Invalid APK")
                check(isExtension(info)) { "Not an extension" }
                check(extensionLib(info) in SUPPORTED_LIBS) { "Unsupported extension" }
                check(!signatures(info).isNullOrEmpty()) { "APK is not signed" }
                val pkg = info.packageName
                check(pkg !in _busy.getAndUpdate { it + pkg }) { "Installation already in progress" }
                try {
                    val target = File(dir, "$pkg.ext")
                    val staged = File(dir, "$pkg.ext.part")
                    val backup = File(dir, "$pkg.bak")
                    staged.delete()
                    tmp.copyTo(staged, overwrite = true)
                    check(staged.setReadOnly()) { "Unable to protect extension" }
                    val hadOld = target.isFile
                    if (hadOld) {
                        backup.setWritable(true)
                        backup.delete()
                        target.copyTo(backup)
                    }
                    try {
                        target.setWritable(true)
                        android.system.Os.rename(staged.path, target.path)
                        loadOne(pkg)
                        val ext = _installed.value.firstOrNull { it.pkg == pkg } ?: error("Unable to load extension")
                        val ok = ext.status == InstalledExt.Status.Loaded || ext.status == InstalledExt.Status.Untrusted
                        if (!ok) error((ext.status as? InstalledExt.Status.Failed)?.message ?: "Unable to load extension")
                        ext
                    } catch (e: Throwable) {
                        if (hadOld) {
                            android.system.Os.rename(backup.path, target.path)
                        } else {
                            target.setWritable(true)
                            target.delete()
                        }
                        loadOne(pkg)
                        throw e
                    } finally {
                        staged.delete()
                        backup.setWritable(true)
                        backup.delete()
                    }
                } finally {
                    _busy.update { it - pkg }
                }
            } finally {
                tmp.delete()
            }
        }
    }

    suspend fun uninstall(pkg: String) = withContext(Dispatchers.IO) {
        File(dir, "$pkg.ext").apply { setWritable(true) }.delete()
        lock.withLock { _installed.value = _installed.value.filterNot { it.pkg == pkg } }
    }

    /** Явна довіра до розширення без підпису доданого репозиторію (як "Довіряти" у Mihon). */
    suspend fun trust(ext: InstalledExt) = withContext(Dispatchers.IO) {
        val key = "${ext.pkg}:${ext.versionCode}:${ext.signature}"
        val set = prefs.getStringSet("trusted", emptySet())!!.filterNot { it.startsWith("${ext.pkg}:") }.toSet() + key
        prefs.edit().putStringSet("trusted", set).apply()
        loadOne(ext.pkg)
    }

    // ---- завантаження класів ----

    suspend fun loadAll() = withContext(Dispatchers.IO) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".ext") }.orEmpty()
        val list = files.map { f -> async { runCatching { load(f) }.getOrNull() } }.awaitAll().filterNotNull()
        lock.withLock { _installed.value = list.sortedBy { it.name.lowercase() } }
        _loaded.value = true
    }

    /** Перестворює джерела розширення (після зміни його налаштувань). */
    suspend fun reloadForSource(sourceId: Long) {
        extensionOf(sourceId)?.let { loadOne(it.pkg) }
    }

    private suspend fun loadOne(pkg: String, requireLoaded: Boolean = false) {
        val f = File(dir, "$pkg.ext")
        val ext = if (f.isFile) runCatching { load(f) }.getOrNull() else null
        if (requireLoaded) check(ext?.status == InstalledExt.Status.Loaded) { "Unable to load extension" }
        lock.withLock {
            _installed.value = (_installed.value.filterNot { it.pkg == pkg } + listOfNotNull(ext)).sortedBy { it.name.lowercase() }
        }
    }

    private fun load(file: File): InstalledExt? {
        // Android 14+ вимагає, щоб завантажуваний код був лише для читання
        if (file.canWrite()) file.setReadOnly()
        val pm = ctx.packageManager
        val path = file.absolutePath
        val info = pm.getPackageArchiveInfo(path, FLAGS) ?: return null
        val app = info.applicationInfo ?: return null
        app.fixBasePaths(path)
        if (!isExtension(info)) return null
        val meta = app.metaData
        val name = meta?.getString(META_NAME) ?: pm.getApplicationLabel(app).toString().substringAfter("Tachiyomi: ")
        val versionName = info.versionName.orEmpty()
        val versionCode = PackageInfoCompat.getLongVersionCode(info)
        val sigs = signatures(info).orEmpty()
        val nsfw = when {
            meta == null -> false
            meta.containsKey(META_WARNING) -> meta.getInt(META_WARNING) == 2
            else -> meta.getInt(META_NSFW) == 1
        }
        val icon = runCatching { pm.getApplicationIcon(app).toBitmap(96, 96, Bitmap.Config.ARGB_8888) }.getOrNull()

        fun result(status: InstalledExt.Status, sources: List<CatalogueSource> = emptyList(), lang: String = "") = InstalledExt(
            name = name, pkg = info.packageName, versionName = versionName, versionCode = versionCode,
            lang = lang, nsfw = nsfw, icon = icon, signature = sigs.lastOrNull(), status = status, sources = sources,
        )

        val lib = extensionLib(info)
        if (lib == null || lib !in SUPPORTED_LIBS) return result(InstalledExt.Status.Unsupported(lib))
        if (sigs.isEmpty()) return result(InstalledExt.Status.Failed("Unsigned"))
        val trustedKeys = _stores.value.map { it.signingKey }.toSet()
        val manual = "${info.packageName}:$versionCode:${sigs.last()}" in prefs.getStringSet("trusted", emptySet())!!
        if (sigs.none { it in trustedKeys } && !manual) return result(InstalledExt.Status.Untrusted)

        return try {
            val loader = DelegateLastPathClassLoader(app.sourceDir, null, ctx.classLoader)
            val classes = meta?.getString(META_CLASS)?.takeIf { it.isNotBlank() }
                ?: return result(InstalledExt.Status.Failed("Malformed extension"))
            val sources = classes.split(";").map { c ->
                val cls = c.trim()
                if (cls.startsWith(".")) info.packageName + cls else cls
            }.flatMap { cls ->
                when (val obj = Class.forName(cls, false, loader).getDeclaredConstructor().newInstance()) {
                    is Source -> listOf(obj)
                    is SourceFactory -> obj.createSources()
                    else -> error("Unknown source class ${obj.javaClass}")
                }
            }.filterIsInstance<CatalogueSource>()
            val langs = sources.map { it.lang }.toSet()
            result(InstalledExt.Status.Loaded, sources, if (langs.size == 1) langs.first() else "all")
        } catch (e: Throwable) {
            val root = generateSequence(e) { it.cause }.last()
            result(InstalledExt.Status.Failed(listOfNotNull(root::class.simpleName, root.message).joinToString(": ")))
        }
    }

    private fun extensionLib(info: PackageInfo): Double? =
        info.applicationInfo?.metaData?.getFloat(META_LIB)?.takeUnless { it == 0f }?.toString()?.toDoubleOrNull()
            ?: info.versionName?.substringBeforeLast('.')?.toDoubleOrNull()

    private fun isExtension(info: PackageInfo) = info.reqFeatures.orEmpty().any { it.name == FEATURE }

    @SuppressLint("PackageManagerGetSignatures")
    private fun signatures(info: PackageInfo): List<String>? {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return null
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return sigs?.map { sha256(it.toByteArray()) }
    }

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** На Android 13+ getPackageArchiveInfo не заповнює шляхи — без них не прочитати ресурси й іконку. */
    private fun ApplicationInfo.fixBasePaths(path: String) {
        if (sourceDir == null) sourceDir = path
        if (publicSourceDir == null) publicSourceDir = path
    }
}

/**
 * Завантажувач класів "спершу своє": системні класи — з boot loader, класи розширення — з його APK,
 * решта (API Tachiyomi, OkHttp, Kotlin…) — із Simba. Портовано з Mihon (Apache-2.0).
 */
private class DelegateLastPathClassLoader(
    dexPath: String,
    librarySearchPath: String?,
    parent: ClassLoader,
) : dalvik.system.PathClassLoader(dexPath, librarySearchPath, parent) {
    private val boot: ClassLoader? = Any::class.java.classLoader

    override fun loadClass(name: String?, resolve: Boolean): Class<*> {
        findLoadedClass(name)?.let { return it }
        if (boot != null) {
            try {
                return boot.loadClass(name)
            } catch (_: ClassNotFoundException) {
            }
        }
        val own = try {
            return findClass(name)
        } catch (e: ClassNotFoundException) {
            e
        }
        return try {
            parent.loadClass(name)
        } catch (_: ClassNotFoundException) {
            throw own
        }
    }

    override fun getResource(name: String?): java.net.URL? =
        boot?.getResource(name) ?: findResource(name) ?: parent?.getResource(name)

    override fun getResources(name: String?): java.util.Enumeration<java.net.URL> {
        val all = buildList {
            boot?.getResources(name)?.let { addAll(it.toList()) }
            findResources(name)?.let { addAll(it.toList()) }
            parent?.getResources(name)?.let { addAll(it.toList()) }
        }
        return java.util.Collections.enumeration(all)
    }
}
