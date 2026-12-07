plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.pylypchuk.simba"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pylypchuk.simba"
        minSdk = 26
        targetSdk = 35
        versionCode = 9
        versionName = "1.4.3"
        resourceConfigurations += listOf("en", "uk", "de", "es", "it", "fr")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // ÐŸÑ–Ð´Ð¿Ð¸ÑÐ°Ð½Ð¾ debug-ÐºÐ»ÑŽÑ‡ÐµÐ¼, Ñ‰Ð¾Ð± release-APK Ð¼Ð¾Ð¶Ð½Ð° Ð±ÑƒÐ»Ð¾ Ð¾Ð´Ñ€Ð°Ð·Ñƒ Ð²ÑÑ‚Ð°Ð½Ð¾Ð²Ð¸Ñ‚Ð¸.
            // Ð”Ð»Ñ Ð¿ÑƒÐ±Ð»Ñ–ÐºÐ°Ñ†Ñ–Ñ— Ð² Google Play Ð·Ð°Ð¼Ñ–Ð½Ñ–Ñ‚ÑŒ Ð½Ð° Ð²Ð»Ð°ÑÐ½Ð¸Ð¹ ÐºÐ»ÑŽÑ‡.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // HTML/XML-Ð¿Ð°Ñ€ÑÐµÑ€ Ð´Ð»Ñ EPUB, FB2, MOBI, DOCX (Ñ– Ð´Ð»Ñ Ð´Ð¶ÐµÑ€ÐµÐ» Ð¼Ð°Ð½Ð³Ð¸).
    implementation("org.jsoup:jsoup:1.22.2")

    // ---- ÐœÐ°Ð½Ð³Ð°/Ð¼Ð°Ð½Ñ…Ð²Ð°: ÑÐµÑ€ÐµÐ´Ð¾Ð²Ð¸Ñ‰Ðµ Ð´Ð»Ñ Ñ€Ð¾Ð·ÑˆÐ¸Ñ€ÐµÐ½ÑŒ Mihon/Tachiyomi (Ñ€ÐµÐ¿Ð¾Ð·Ð¸Ñ‚Ð¾Ñ€Ñ–Ñ— Ð½Ð° ÐºÑˆÑ‚Ð°Ð»Ñ‚ keiyoushi) ----
    // Ð Ð¾Ð·ÑˆÐ¸Ñ€ÐµÐ½Ð½Ñ Ð½Ðµ Ð½ÐµÑÑƒÑ‚ÑŒ Ñ†Ñ– Ð±Ñ–Ð±Ð»Ñ–Ð¾Ñ‚ÐµÐºÐ¸ Ð² ÑÐ¾Ð±Ñ–, Ð° Ð±ÐµÑ€ÑƒÑ‚ÑŒ Ñ—Ñ… Ñƒ Ð·Ð°ÑÑ‚Ð¾ÑÑƒÐ½ÐºÑƒ, Ñ‚Ð¾Ð¶ Ð²ÐµÑ€ÑÑ–Ñ— Ð¼Ð°ÑŽÑ‚ÑŒ Ð±ÑƒÑ‚Ð¸ ÑÑƒÐ¼Ñ–ÑÐ½Ñ–
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json-okio:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    implementation("com.squareup.okhttp3:okhttp-brotli:5.3.2")
    implementation("com.squareup.okhttp3:okhttp-zstd:5.3.2")
    implementation("uy.kohesive.injekt:injekt-core:1.16.1")
    implementation("io.reactivex:rxjava:1.3.8")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("com.github.zhanghai.quickjs-java:quickjs-android:547f5b1597")
    implementation("com.squareup.logcat:logcat:0.1")
    implementation("org.jspecify:jspecify:1.0.1")
    // ÐžÐ±ÐºÐ»Ð°Ð´Ð¸Ð½ÐºÐ¸ Ð¹ ÑÑ‚Ð¾Ñ€Ñ–Ð½ÐºÐ¸ Ð¼Ð°Ð½Ð³Ð¸
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")
}
