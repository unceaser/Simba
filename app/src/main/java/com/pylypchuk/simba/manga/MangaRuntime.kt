package com.pylypchuk.simba.manga

import android.app.Application
import android.content.Context
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.InjektScope
import uy.kohesive.injekt.api.InjektionException
import uy.kohesive.injekt.api.TypeReference
import java.lang.reflect.Type

/**
 * Середовище для розширень Mihon/Tachiyomi. Розширення (APK з репозиторіїв на кшталт keiyoushi)
 * беруть усе потрібне через Injekt: застосунок, Json, мережевий клієнт тощо — як у Mihon.
 */
object MangaRuntime {
    lateinit var app: Application
        private set

    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
        coerceInputValues = true
    }

    @OptIn(ExperimentalSerializationApi::class)
    val protoBuf: ProtoBuf = ProtoBuf

    lateinit var network: NetworkHelper
        private set

    val javaScriptEngine: JavaScriptEngine by lazy { JavaScriptEngine(app) }

    fun init(app: Application, scope: CoroutineScope) {
        this.app = app
        network = NetworkHelper(app, scope)
        Injekt = InjektScope(SimbaInjektRegistrar(app))
    }
}

/** Лише читання: розширенням видно той самий набір об'єктів, що й у Mihon. */
private class SimbaInjektRegistrar(private val application: Application) : InjektRegistrar {

    private val bindings = mapOf<Type, () -> Any>(
        Application::class.java to { application },
        Context::class.java to { application },
        Json::class.java to { MangaRuntime.json },
        ProtoBuf::class.java to { MangaRuntime.protoBuf },
        NetworkHelper::class.java to { MangaRuntime.network },
        JavaScriptEngine::class.java to { MangaRuntime.javaScriptEngine },
    )

    override fun <R : Any> getInstance(forType: Type): R = getInstanceOrNull(forType)
        ?: throw InjektionException("$forType is not available to extensions in Simba")

    override fun <R : Any> getInstanceOrElse(forType: Type, default: R): R = getInstanceOrNull(forType) ?: default

    override fun <R : Any> getInstanceOrElse(forType: Type, default: () -> R): R =
        getInstanceOrNull(forType) ?: default()

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any> getInstanceOrNull(forType: Type): R? = bindings[forType]?.invoke() as R?

    override fun <R : Any, K : Any> getKeyedInstance(forType: Type, key: K): R = unsupported()
    override fun <R : Any, K : Any> getKeyedInstanceOrElse(forType: Type, key: K, default: R): R = unsupported()
    override fun <R : Any, K : Any> getKeyedInstanceOrElse(forType: Type, key: K, default: () -> R): R = unsupported()
    override fun <R : Any, K : Any> getKeyedInstanceOrNull(forType: Type, key: K): R? = unsupported()
    override fun <R : Any> getLogger(expectedLoggerType: Type, byName: String): R = unsupported()
    override fun <R : Any, T : Any> getLogger(expectedLoggerType: Type, forClass: Class<T>): R = unsupported()

    override fun <T : Any> addSingleton(forType: TypeReference<T>, singleInstance: T) = readOnly()
    override fun <R : Any> addSingletonFactory(forType: TypeReference<R>, factoryCalledOnce: () -> R) = readOnly()
    override fun <R : Any> addFactory(forType: TypeReference<R>, factoryCalledEveryTime: () -> R) = readOnly()
    override fun <R : Any> addPerThreadFactory(forType: TypeReference<R>, factoryCalledOncePerThread: () -> R) = readOnly()
    override fun <R : Any, K : Any> addPerKeyFactory(forType: TypeReference<R>, factoryCalledPerKey: (K) -> R) = readOnly()
    override fun <R : Any, K : Any> addPerThreadPerKeyFactory(
        forType: TypeReference<R>,
        factoryCalledPerKeyPerThread: (K) -> R,
    ) = readOnly()

    override fun <R : Any> addLoggerFactory(
        forLoggerType: TypeReference<R>,
        factoryByName: (String) -> R,
        factoryByClass: (Class<Any>) -> R,
    ) = readOnly()

    override fun <O : Any, T : O> addAlias(existingRegisteredType: TypeReference<T>, otherAncestorOrInterface: TypeReference<O>) =
        readOnly()

    override fun <T : Any> hasFactory(forType: TypeReference<T>): Boolean = forType.type in bindings
    override fun importModule(submodule: InjektModule) = readOnly()

    private fun readOnly(): Nothing = throw UnsupportedOperationException("Injekt is read-only in Simba")
    private fun unsupported(): Nothing = throw UnsupportedOperationException("Not supported in Simba")
}
