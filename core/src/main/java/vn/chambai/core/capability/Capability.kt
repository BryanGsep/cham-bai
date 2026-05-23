package vn.chambai.core.capability

/**
 * A capability a feature requires from the device.
 * Each feature declares its requirements as a list of these.
 */
sealed class Capability {
    data class MinSdk(val api: Int) : Capability()
    data class MinRamGb(val gb: Float) : Capability()
    data class MinSocTier(val tier: SocTier) : Capability()
    data object Camera : Capability()
    data object NeuralAccelerator : Capability()
    data object Internet : Capability()
    data object GooglePlayServices : Capability()
    data class StorageMb(val mb: Long) : Capability()
}

enum class SocTier(val rank: Int) {
    ENTRY(1),      // Helio G36, SD 4xx
    MID(2),        // SD 6xx-7xx, Helio G80+
    FLAGSHIP(3);   // SD 8 Gen 1+, Tensor G2+

    fun atLeast(other: SocTier) = rank >= other.rank
}

/**
 * Result of a capability check — either available, or unavailable with reasons.
 */
sealed class CapabilityResult {
    data object Available : CapabilityResult()
    data class Unavailable(val missing: List<MissingCapability>) : CapabilityResult()
}

data class MissingCapability(
    val capability: Capability,
    val required: String,
    val actual: String
)
