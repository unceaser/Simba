package com.pylypchuk.simba.manga

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** Дозволи, без яких Android або оболонка виробника зупиняють Simba у фоні. */
internal object BackgroundAccess {
    /**
     * @param unrestricted користувач зняв обмеження батареї: фонову роботу не відкладають, а сервіс може стартувати з фону
     * @param blocked користувач сам заборонив Simba фонову роботу — тоді не спрацюють ні будильник, ні задачі
     * @param maker власний контроль виробника поверх Android. Чи дозволено там Simba, він не повідомляє
     */
    data class State(val unrestricted: Boolean, val blocked: Boolean, val maker: Maker?)

    enum class Maker {
        /** Окремий дозвіл на автозапуск: Xiaomi, Huawei, OPPO, vivo та інші. */
        AUTOSTART,

        /** Motorola обмежує фон за власними правилами, а винятки задають у налаштуваннях батареї. */
        MOTOROLA,
    }

    // Системний застосунок Motorola, який стежить за фоном; він є, зокрема, на Edge 50 Fusion з Android 16
    private const val BATTERY_CARE = "com.motorola.batterycare"

    // Застосунки, якими виробники обмежують автозапуск, та їхні екрани. Назви екранів — із відкритої бібліотеки
    // AutoStarter. Порожній список: екран невідомий, ведемо на сторінку Simba в налаштуваннях телефона.
    private val vendors = mapOf(
        // Xiaomi, Redmi, POCO
        "com.miui.securitycenter" to listOf("com.miui.permcenter.autostart.AutoStartManagementActivity"),
        // Huawei
        "com.huawei.systemmanager" to listOf(
            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager.optimize.process.ProtectActivity",
        ),
        // Honor
        "com.hihonor.systemmanager" to emptyList(),
        // OPPO, realme, OnePlus
        "com.coloros.safecenter" to listOf(
            "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter.startupapp.StartupAppListActivity",
        ),
        "com.oppo.safe" to listOf("com.oppo.safe.permission.startup.StartupAppListActivity"),
        "com.oplus.safecenter" to emptyList(),
        "com.oneplus.security" to listOf("com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
        // vivo, iQOO
        "com.vivo.permissionmanager" to listOf("com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        "com.iqoo.secure" to listOf(
            "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        ),
        // ASUS
        "com.asus.mobilemanager" to listOf(
            "com.asus.mobilemanager.autostart.AutoStartActivity",
            "com.asus.mobilemanager.powersaver.PowerSaverSettings",
        ),
        // LeEco
        "com.letv.android.letvsafe" to listOf("com.letv.android.letvsafe.AutobootManageActivity"),
        // Nokia
        "com.evenwell.powersaving.g3" to listOf("com.evenwell.powersaving.g3.exception.PowerSaverExceptionActivity"),
    )

    fun read(context: Context) = State(
        unrestricted = context.getSystemService(PowerManager::class.java)!!.isIgnoringBatteryOptimizations(context.packageName),
        blocked = Build.VERSION.SDK_INT >= 28 && context.getSystemService(ActivityManager::class.java)!!.isBackgroundRestricted,
        maker = when {
            vendors.keys.any { installed(context, it) } -> Maker.AUTOSTART
            installed(context, BATTERY_CARE) -> Maker.MOTOROLA
            else -> null
        },
    )

    // Google Play просить такого дозволу без потреби не питати. Simba питає лише для режиму, який вмикає сам користувач.
    @SuppressLint("BatteryLife")
    fun batteryRequest(context: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self(context))

    /** Відкриває налаштування виробника, а якщо оболонка не пускає туди напряму — сторінку Simba в налаштуваннях. */
    fun openMaker(context: Context, maker: Maker) {
        val screens = when (maker) {
            Maker.AUTOSTART -> vendors.filterKeys { installed(context, it) }
                .flatMap { (pkg, names) -> names.map { Intent().setComponent(ComponentName(pkg, it)) } }
            // Назва самого екрана Motorola невідома, але пункт є в розділі «Батарея»
            Maker.MOTOROLA -> listOf(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        }
        (screens + appInfo(context)).any { open(context, it) }
    }

    fun openAppInfo(context: Context) {
        open(context, appInfo(context))
    }

    private fun appInfo(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self(context))

    private fun self(context: Context): Uri = Uri.fromParts("package", context.packageName, null)

    // Екрана може не бути, або він закритий від сторонніх застосунків (SecurityException)
    private fun open(context: Context, intent: Intent): Boolean =
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    private fun installed(context: Context, pkg: String): Boolean =
        runCatching { context.packageManager.getApplicationInfo(pkg, 0).enabled }.getOrDefault(false)
}
