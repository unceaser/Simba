import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// ---- ÐŸÑ–Ð´Ð¿Ð¸Ñ release ----
// ÐšÐ»ÑŽÑ‡Ñ– Ð»ÐµÐ¶Ð°Ñ‚ÑŒ Ð¿Ð¾Ð·Ð° Ð¿Ñ€Ð¾Ñ”ÐºÑ‚Ð¾Ð¼, Ñƒ Ð¿Ð°Ð¿Ñ†Ñ–, Ð½Ð° ÑÐºÑƒ Ð²ÐºÐ°Ð·ÑƒÑ” Ð²Ð»Ð°ÑÑ‚Ð¸Ð²Ñ–ÑÑ‚ÑŒ simba.signing
// (Ñƒ ~/.gradle/gradle.properties). Ð¢Ð°Ð¼ signing.properties Ð· Ð½Ð°Ð·Ð²Ð°Ð¼Ð¸ Ñ„Ð°Ð¹Ð»Ñ–Ð² Ñ– Ð¿Ð°Ñ€Ð¾Ð»ÑÐ¼Ð¸.
// Ð‘ÐµÐ· Ñ†Ñ–Ñ”Ñ— Ð¿Ð°Ð¿ÐºÐ¸ release Ð¿Ñ–Ð´Ð¿Ð¸ÑÑƒÑ”Ñ‚ÑŒÑÑ debug-ÐºÐ»ÑŽÑ‡ÐµÐ¼ Ñ†ÑŒÐ¾Ð³Ð¾ ÐºÐ¾Ð¼Ð¿'ÑŽÑ‚ÐµÑ€Ð°: Ñ‚Ð°Ðº Ð·Ð±Ð¸Ñ€Ð°ÑŽÑ‚ÑŒ ÑƒÑÑ–, Ñ…Ñ‚Ð¾ Ð±ÐµÑ€Ðµ ÐºÐ¾Ð´,
// Ð°Ð»Ðµ Ñ‚Ð°ÐºÐ¸Ð¹ APK Ð½Ðµ Ð²ÑÑ‚Ð°Ð½Ð¾Ð²Ð¸Ñ‚ÑŒÑÑ Ð¿Ð¾Ð²ÐµÑ€Ñ… Ð¾Ñ„Ñ–Ñ†Ñ–Ð¹Ð½Ð¾Ñ— Simba (Ñ–Ð½ÑˆÐ¸Ð¹ ÐºÐ»ÑŽÑ‡).
val signingDir: File? = (findProperty("simba.signing") as String?)?.let(::File)
    ?.takeIf { File(it, "signing.properties").isFile }
val signingProps = Properties().apply {
    signingDir?.let { d -> File(d, "signing.properties").inputStream().use { load(it) } }
}
fun signing(key: String): String = signingProps.getProperty(key)?.trim()
    ?: error("signing.properties: Ð½ÐµÐ¼Ð°Ñ” $key")

android {
    namespace = "com.pylypchuk.simba"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pylypchuk.simba"
        minSdk = 26
        targetSdk = 35
        versionCode = 43
        versionName = "1.6.8.1"
        resourceConfigurations += listOf("en", "uk", "de", "es", "it", "fr")
    }

    signingConfigs {
        if (signingDir != null) {
            // ÐŸÐµÑ€ÑˆÐ¸Ð¹ ÐºÐ»ÑŽÑ‡ Simba (ÐºÐ¾Ð»Ð¸ÑˆÐ½Ñ–Ð¹ debug-ÐºÐ»ÑŽÑ‡). ÐÐ¸Ð¼ Ð¿Ñ–Ð´Ð¿Ð¸ÑÐ°Ð½Ñ– Ð²ÑÑ– Ð²ÐµÑ€ÑÑ–Ñ— Ð´Ð¾ Ñ€Ð¾Ñ‚Ð°Ñ†Ñ–Ñ—.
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

    // HTML/XML-Ð¿Ð°Ñ€ÑÐµÑ€ Ð´Ð»Ñ EPUB, FB2, MOBI, DOCX (Ñ– Ð´Ð»Ñ Ð´Ð¶ÐµÑ€ÐµÐ» Ð¼Ð°Ð½Ð³Ð¸).
    implementation("org.jsoup:jsoup:1.22.2")

    // ---- ÐœÐ°Ð½Ð³Ð°/Ð¼Ð°Ð½Ñ…Ð²Ð°: ÑÐµÑ€ÐµÐ´Ð¾Ð²Ð¸Ñ‰Ðµ Ð´Ð»Ñ Ñ€Ð¾Ð·ÑˆÐ¸Ñ€ÐµÐ½ÑŒ Mihon/Tachiyomi (Ñ€ÐµÐ¿Ð¾Ð·Ð¸Ñ‚Ð¾Ñ€Ñ–Ñ— Ñ€Ð¾Ð·ÑˆÐ¸Ñ€ÐµÐ½ÑŒ) ----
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

// ---- Ð“Ð¾Ñ‚Ð¾Ð²Ð¸Ð¹ APK Ñ– Ñ€Ð¾Ñ‚Ð°Ñ†Ñ–Ñ ÐºÐ»ÑŽÑ‡Ð° ----
// ÐŸÑ–ÑÐ»Ñ assembleRelease ÐºÐ»Ð°Ð´ÐµÐ¼Ð¾ Ð³Ð¾Ñ‚Ð¾Ð²Ð¸Ð¹ Ñ„Ð°Ð¹Ð» Ñƒ build/outputs/simba/Simba-<Ð²ÐµÑ€ÑÑ–Ñ>.apk; ÑÐ°Ð¼ app-release.apk
// Ð½Ðµ Ñ‡Ñ–Ð¿Ð°Ñ”Ð¼Ð¾ (Ñ–Ð½Ð°ÐºÑˆÐµ Gradle Ð½Ðµ Ð¿Ð¾Ð¼Ñ–Ñ‡Ð°Ñ” Ð·Ð¼Ñ–Ð½Ð¸ Ð¹ Ð½Ð°ÑÑ‚ÑƒÐ¿Ð½Ð° Ð·Ð±Ñ–Ñ€ÐºÐ° Ð»Ð¸ÑˆÐ°Ñ” ÑÑ‚Ð°Ñ€Ð¸Ð¹ Ñ„Ð°Ð¹Ð»).
// rotate=true Ñƒ signing.properties: Ñ„Ð°Ð¹Ð» Ð¿ÐµÑ€ÐµÐ¿Ð¸ÑÑƒÑ”Ð¼Ð¾ Ñ‡ÐµÑ€ÐµÐ· apksigner â€” Ð¿ÐµÑ€ÑˆÐ¸Ð¹ ÐºÐ»ÑŽÑ‡ (v2) Ð¿Ð»ÑŽÑ Ð½Ð¾Ð²Ð¸Ð¹ (v3)
// Ñ–Ð· Ð»Ð°Ð½Ñ†ÑŽÐ¶ÐºÐ¾Ð¼ Ñ€Ð¾Ñ‚Ð°Ñ†Ñ–Ñ—. Android 9+ Ð¿Ñ–ÑÐ»Ñ Ð¾Ð½Ð¾Ð²Ð»ÐµÐ½Ð½Ñ Ð¿ÐµÑ€ÐµÑ…Ð¾Ð´Ð¸Ñ‚ÑŒ Ð½Ð° Ð½Ð¾Ð²Ð¸Ð¹ ÐºÐ»ÑŽÑ‡, Android 8 Ñ– Ð´Ð°Ð»Ñ– Ð¿ÐµÑ€ÐµÐ²Ñ–Ñ€ÑÑ”
// Ð¿ÐµÑ€ÑˆÐ¸Ð¹, Ñ‚Ð¾Ð¶ Ð¾Ð½Ð¾Ð²Ð»ÐµÐ½Ð½Ñ ÑÑ‚Ð°Ð²Ð¸Ñ‚ÑŒÑÑ Ð¿Ð¾Ð²ÐµÑ€Ñ… Ð±ÑƒÐ´ÑŒ-ÑÐºÐ¾Ñ— Ð¿Ð¾Ð¿ÐµÑ€ÐµÐ´Ð½ÑŒÐ¾Ñ— Ð²ÐµÑ€ÑÑ–Ñ—.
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
