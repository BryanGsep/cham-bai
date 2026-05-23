package vn.chambai.core.capability

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import android.os.Environment

/**
 * Inspects the current device and decides whether a feature can run.
 *
 * Single source of truth for "does this phone support feature X?".
 * Each Feature module asks this checker before exposing its UI.
 */
class CapabilityChecker(private val context: Context) {

    private val activityManager by lazy {
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    }

    private val connectivityManager by lazy {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    /** Total physical RAM in GB (rounded down to one decimal). */
    val totalRamGb: Float by lazy {
        val mi = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(mi)
        (mi.totalMem / 1_073_741_824f).let { kotlin.math.round(it * 10) / 10 }
    }

    /** Heuristic SoC tier from Build.HARDWARE / Build.BOARD. */
    val socTier: SocTier by lazy { detectSocTier() }

    val sdkInt: Int = Build.VERSION.SDK_INT

    val hasCamera: Boolean by lazy {
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }

    val hasNeuralAccelerator: Boolean by lazy {
        // NNAPI exists from API 27, but only useful on 28+ with capable hardware
        sdkInt >= Build.VERSION_CODES.P
    }

    val hasInternet: Boolean
        get() {
            val net = connectivityManager.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(net) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }

    val hasGooglePlayServices: Boolean by lazy {
        try {
            context.packageManager.getPackageInfo("com.google.android.gms", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    val freeStorageMb: Long
        get() {
            val stat = StatFs(Environment.getDataDirectory().path)
            return stat.availableBytes / 1_048_576L
        }

    /**
     * Check whether a feature can run.
     * Returns Available if all required capabilities are present, or
     * Unavailable with a list of missing capabilities (for UX).
     */
    fun check(required: List<Capability>): CapabilityResult {
        val missing = required.mapNotNull { cap -> evaluate(cap) }
        return if (missing.isEmpty()) {
            CapabilityResult.Available
        } else {
            CapabilityResult.Unavailable(missing)
        }
    }

    private fun evaluate(cap: Capability): MissingCapability? = when (cap) {
        is Capability.MinSdk -> {
            if (sdkInt >= cap.api) null
            else MissingCapability(cap, "Android API ${cap.api}+", "Android API $sdkInt")
        }

        is Capability.MinRamGb -> {
            if (totalRamGb >= cap.gb) null
            else MissingCapability(cap, "${cap.gb} GB RAM", "$totalRamGb GB RAM")
        }

        is Capability.MinSocTier -> {
            if (socTier.atLeast(cap.tier)) null
            else MissingCapability(cap, cap.tier.label(), socTier.label())
        }

        Capability.Camera -> {
            if (hasCamera) null
            else MissingCapability(cap, "Camera", "Không có camera")
        }

        Capability.NeuralAccelerator -> {
            if (hasNeuralAccelerator) null
            else MissingCapability(cap, "Bộ tăng tốc AI (Android 9+)", "Android $sdkInt")
        }

        Capability.Internet -> {
            if (hasInternet) null
            else MissingCapability(cap, "Kết nối Internet", "Không có mạng")
        }

        Capability.GooglePlayServices -> {
            if (hasGooglePlayServices) null
            else MissingCapability(cap, "Google Play Services", "Không tìm thấy")
        }

        is Capability.StorageMb -> {
            if (freeStorageMb >= cap.mb) null
            else MissingCapability(cap, "${cap.mb} MB trống", "$freeStorageMb MB trống")
        }
    }

    private fun detectSocTier(): SocTier {
        val board = Build.BOARD.lowercase()
        val hardware = Build.HARDWARE.lowercase()
        val combined = "$board $hardware"

        // Flagship Qualcomm/Tensor/Dimensity
        val flagshipPatterns = listOf(
            "sm8", "sm84", "sm85",          // Snapdragon 8xx
            "kalama", "lahaina", "taro",    // Codenames
            "tensor", "gs1", "gs2", "gs3",  // Google Tensor
            "mt689", "mt699"                // Dimensity 9000+
        )
        if (flagshipPatterns.any { it in combined }) return SocTier.FLAGSHIP

        // Mid-range
        val midPatterns = listOf(
            "sm7", "sm67", "sm66",          // Snapdragon 6xx-7xx
            "mt6877", "mt6883", "mt6885",   // Dimensity 800-1200
            "mt6789", "mt6855"
        )
        if (midPatterns.any { it in combined }) return SocTier.MID

        // Default = entry
        return SocTier.ENTRY
    }

    private fun SocTier.label(): String = when (this) {
        SocTier.ENTRY -> "Entry-level (Snapdragon 4xx, Helio G3x)"
        SocTier.MID -> "Mid-range (Snapdragon 6xx/7xx, Helio G8x+)"
        SocTier.FLAGSHIP -> "Flagship (Snapdragon 8 Gen 1+, Tensor G2+)"
    }
}
