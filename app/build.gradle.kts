import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// ---- Підпис release ----
// Ключі лежать поза проєктом, у папці, на яку вказує властивість simba.signing
// (у ~/.gradle/gradle.properties). Там signing.properties з назвами файлів і паролями.
// Без цієї папки release підписується debug-ключем цього комп'ютера: так збирають усі, хто бере код,
// але такий APK не встановиться поверх офіційної Simba (інший ключ).
val signingDir: File? = (findProperty("simba.signing") as String?)?.let(::File)
    ?.takeIf { File(it, "signing.properties").isFile }
val signingProps = Properties().apply {
    signingDir?.let { d -> File(d, "signing.properties").inputStream().use { load(it) } }
}
fun signing(key: String): String = signingProps.getProperty(key)?.trim()
    ?: error("signing.properties: немає $key")

android {
    namespace = "com.pylypchuk.simba"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pylypchuk.simba"
        minSdk = 26
        targetSdk = 35
        versionCode = 36
        versionName = "1.6.6.1"
        resourceConfigurations += listOf("en", "uk", "de", "es", "it", "fr")
    }

    signingConfigs {
        if (signingDir != null) {
            // Перший ключ Simba (колишній debug-ключ). Ним підписані всі версії до ротації.
            create("simba") {
                storeFile = File(signingDir, signing("oldStore"))
                storePassword = signing("oldPass")
                keyAlias = signing("oldAlias")
                keyPassword = signing("oldPass")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName(if (signingDir != null) "simba" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // No encrypted dependency report in the APK: only Google can read it, and FOSS repositories
    // such as IzzyOnDroid flag it as an unknown blob
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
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
    testImplementation("junit:junit:4.13.2")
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

    // HTML/XML-парсер для EPUB, FB2, MOBI, DOCX (і для джерел манги).
    implementation("org.jsoup:jsoup:1.22.2")

    // ---- Манга/манхва: середовище для розширень Mihon/Tachiyomi (репозиторії розширень) ----
    // Розширення не несуть ці бібліотеки в собі, а беруть їх у застосунку, тож версії мають бути сумісні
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
    // Обкладинки й сторінки манги
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")
}

// ---- Готовий APK і ротація ключа ----
// Після assembleRelease кладемо готовий файл у build/outputs/simba/Simba-<версія>.apk; сам app-release.apk
// не чіпаємо (інакше Gradle не помічає зміни й наступна збірка лишає старий файл).
// rotate=true у signing.properties: файл переписуємо через apksigner — перший ключ (v2) плюс новий (v3)
// із ланцюжком ротації. Android 9+ після оновлення переходить на новий ключ, Android 8 і далі перевіряє
// перший, тож оновлення ставиться поверх будь-якої попередньої версії.
if (signingDir != null) {
    val sdkDir = androidComponents.sdkComponents.sdkDirectory
    val toolsVersion = android.buildToolsVersion
    val version = android.defaultConfig.versionName
    val dir = signingDir
    val rotate = signingProps.getProperty("rotate")?.trim() == "true"
    tasks.matching { it.name == "assembleRelease" }.configureEach {
        doLast {
            val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
            val out = layout.buildDirectory.file("outputs/simba/Simba-$version.apk").get().asFile
            out.parentFile.mkdirs()
            out.delete()
            if (!rotate) {
                apk.copyTo(out)
                return@doLast
            }
            val win = System.getProperty("os.name").startsWith("Windows")
            val tool = sdkDir.get().asFile.resolve("build-tools/$toolsVersion/" + if (win) "apksigner.bat" else "apksigner")
            val cmd = listOf(
                tool.path, "sign",
                "--ks", File(dir, signing("oldStore")).path, "--ks-key-alias", signing("oldAlias"),
                "--ks-pass", "pass:" + signing("oldPass"),
                "--next-signer",
                "--ks", File(dir, signing("newStore")).path, "--ks-key-alias", signing("newAlias"),
                "--ks-pass", "file:" + File(dir, signing("newPassFile")).path,
                "--lineage", File(dir, signing("lineage")).path,
                "--rotation-min-sdk-version", "28",
                "--v4-signing-enabled", "false",
                "--out", out.path, apk.path,
            )
            val proc = ProcessBuilder(cmd).redirectErrorStream(true)
                .apply { environment()["JAVA_HOME"] = System.getProperty("java.home") }.start()
            val log = proc.inputStream.bufferedReader().readText()
            check(proc.waitFor() == 0) { "apksigner: $log" }
        }
    }
}
