package vn.chambai.core.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import vn.chambai.core.capability.Capability

/**
 * A single feature module surface. Registered with [FeatureRegistry] so the
 * home screen can list it and the capability checker can gate it.
 */
data class FeatureDescriptor(
    val id: String,
    val titleResId: Int,
    val descriptionResId: Int,
    val icon: ImageVector,
    val route: String,
    val requiredCapabilities: List<Capability>,
    val cloudFallbackRoute: String? = null
)
