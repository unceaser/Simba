// Новіший R8: вбудований в AGP 8.7 не розуміє метадані Kotlin 2.4 (потрібна для розширень манги)
buildscript {
    repositories { google() }
    dependencies { classpath("com.android.tools:r8:9.5.34") }
}
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.10" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.10" apply false
}
