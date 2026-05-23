package vn.chambai.feature.copydetect

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GroupOff
import vn.chambai.core.capability.Capability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry

object CopyDetectFeature {
    const val ROUTE = "copy_detect"
    const val ROUTE_PAIRS = "copy_detect/pairs/{examCode}"
    const val ROUTE_COMPARE = "copy_detect/compare/{historyA}/{historyB}"
    const val ID = "feature.copy_detect"

    fun pairsRoute(examCode: String) = "copy_detect/pairs/$examCode"
    fun compareRoute(a: Long, b: Long) = "copy_detect/compare/$a/$b"

    fun register() {
        FeatureRegistry.register(
            FeatureDescriptor(
                id = ID,
                titleResId = R.string.copy_detect_feature_title,
                descriptionResId = R.string.copy_detect_feature_desc,
                icon = Icons.Default.GroupOff,
                route = ROUTE,
                requiredCapabilities = listOf(Capability.MinSdk(24))
            )
        )
    }
}
