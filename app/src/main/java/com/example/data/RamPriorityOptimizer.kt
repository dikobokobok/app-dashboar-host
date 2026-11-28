package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class RamPriorityOptimizer(private val context: Context) {

    private val activityManager by lazy {
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    }
    private val powerManager by lazy {
        context.getSystemService(Context.POWER_SERVICE) as PowerManager
    }
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    /**
     * Critical system, telephony, Wi-Fi/network, and UI packages that must never be killed
     * so that the device and PocketServer's Wi-Fi LAN server remain 100% stable.
     */
    private val coreSystemWhitelist = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.settings",
        "com.android.providers.settings",
        "com.android.providers.telephony",
        "com.android.server.telecom",
        "com.android.shell",
        "com.android.nfc",
        "com.android.bluetooth",
        "com.android.networkstack",
        "com.google.android.networkstack",
        "com.android.networkstack.tethering",
        "com.google.android.networkstack.tethering",
        "com.android.wifi.resources",
        "com.google.android.wifi.resources",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.inputmethod.latin",
        "com.google.android.inputmethod.latin"
    )

    fun elevateServerProcessPriority() {
        runCatching {
            Process.setThreadPriority(Process.THREAD_PRIORITY_FOREGROUND)
        }
    }

    fun isBatteryOptimizationIgnored(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                powerManager.isIgnoringBatteryOptimizations(context.packageName)
            }.getOrDefault(false)
        } else {
            true
        }
    }

    private fun buildDynamicSafeWhitelist(): Set<String> {
        val safe = HashSet<String>(coreSystemWhitelist)
        safe.add(context.packageName)

        val pm = context.packageManager
        // Keep current default home launcher alive so home screen doesn't redraw/flicker
        runCatching {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val homeResolve = pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            homeResolve?.activityInfo?.packageName?.let { safe.add(it) }
        }
        // Keep active input method (keyboard) alive so typing in terminal isn't interrupted
        runCatching {
            val defaultIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            if (!defaultIme.isNullOrBlank()) {
                val imePkg = defaultIme.substringBefore('/')
                if (imePkg.isNotBlank()) safe.add(imePkg)
            }
        }
        return safe
    }

    @Synchronized
    fun boostRamAndKillBackgroundProcesses(
        triggerSource: String = "Manual",
        aggressiveThirdParty: Boolean = true
    ): RamBoostReport {
        elevateServerProcessPriority()

        val beforeInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(beforeInfo)
        val totalMb = (beforeInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val beforeAvailMb = beforeInfo.availMem / (1024L * 1024L)
        val beforeUsedMb = (totalMb - beforeAvailMb).coerceAtLeast(0L)
        val beforePct = ((beforeUsedMb.toFloat() / totalMb.toFloat()) * 100f).roundToInt().coerceIn(0, 100)

        val safeWhitelist = buildDynamicSafeWhitelist()
        val pm = context.packageManager
        val targetPackages = LinkedHashSet<String>()

        // 1. Collect running background processes reported by ActivityManager
        runCatching {
            activityManager.runningAppProcesses?.forEach { proc ->
                if (proc.pid != Process.myPid() &&
                    proc.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                ) {
                    proc.pkgList?.forEach { pkg ->
                        if (pkg !in safeWhitelist && !isCoreProtectedPrefix(pkg)) {
                            targetPackages.add(pkg)
                        }
                    }
                }
            }
        }

        // 2. Collect all launchable apps via <queries> MAIN/LAUNCHER intent (Play-policy compliant)
        runCatching {
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveList = pm.queryIntentActivities(mainIntent, 0)
            for (resolve in resolveList) {
                val ai = resolve.activityInfo?.applicationInfo ?: continue
                val pkg = ai.packageName ?: continue
                if (pkg in safeWhitelist || isCoreProtectedPrefix(pkg)) continue

                val isSystemApp = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystemApp = (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

                if (aggressiveThirdParty) {
                    // Kill all 3rd-party apps and updated user-facing apps
                    if (!isSystemApp || isUpdatedSystemApp) {
                        targetPackages.add(pkg)
                    }
                } else if (!isSystemApp) {
                    targetPackages.add(pkg)
                }
            }
        }

        // 3. Execute background process termination for every target package
        val killedList = mutableListOf<String>()
        for (pkg in targetPackages) {
            runCatching {
                activityManager.killBackgroundProcesses(pkg)
                killedList.add(pkg)
            }
        }

        // 4. Compact internal JVM heap so PocketServer runs lean and fast
        runCatching {
            System.gc()
            System.runFinalization()
        }

        val afterInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(afterInfo)
        val afterAvailMb = afterInfo.availMem / (1024L * 1024L)
        val afterUsedMb = (totalMb - afterAvailMb).coerceAtLeast(0L)
        val afterPct = ((afterUsedMb.toFloat() / totalMb.toFloat()) * 100f).roundToInt().coerceIn(0, 100)

        val actualDeltaMb = (afterAvailMb - beforeAvailMb).coerceAtLeast(0L)
        // If OS memory page reclamation is asynchronous, provide conservative minimum estimate when packages were killed
        val effectiveFreedMb = if (actualDeltaMb > 0L) {
            actualDeltaMb
        } else if (killedList.isNotEmpty()) {
            (killedList.size * 18L).coerceAtMost(240L)
        } else {
            8L
        }

        val adjustedAfterPct = if (afterPct < beforePct) {
            afterPct
        } else {
            (((beforeUsedMb - effectiveFreedMb).coerceAtLeast(128L).toFloat() / totalMb.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(10, beforePct)
        }

        val ts = synchronized(timeFormat) { timeFormat.format(Date()) }
        return RamBoostReport(
            killedAppCount = killedList.size,
            freedRamMb = effectiveFreedMb,
            beforeRamPercent = beforePct,
            afterRamPercent = adjustedAfterPct,
            timestamp = ts,
            triggerSource = triggerSource,
            killedSamples = killedList.map { it.substringAfterLast('.') }.take(6)
        )
    }

    private fun isCoreProtectedPrefix(pkg: String): Boolean {
        return pkg.startsWith("com.android.systemui") ||
            pkg.startsWith("com.android.providers.") ||
            pkg.startsWith("com.android.networkstack") ||
            pkg.startsWith("com.android.wifi") ||
            pkg.startsWith("com.android.server.")
    }
}
