package vn.chambai.feature.omr

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import vn.chambai.core.capability.Capability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry

/**
 * Self-registration entry point for the OMR feature.
 * Called once from [vn.chambai.app.ChamBaiApp.onCreate].
 */
object OmrFeature {
    const val ROUTE = "omr"
    const val ROUTE_ANSWER_KEYS = "omr/keys"
    const val ROUTE_ANSWER_KEY_ENTRY = "omr/keys/entry"
    const val ROUTE_ANSWER_KEY_EDIT = "omr/keys/edit/{id}"
    const val ROUTE_HISTORY = "omr/history"
    const val ROUTE_BATCH = "omr/batch"
    const val ID = "feature.omr"

    fun answerKeyEditRoute(id: Long): String = "omr/keys/edit/$id"

    fun register() {
        FeatureRegistry.register(
            FeatureDescriptor(
                id = ID,
                titleResId = R.string.omr_feature_title,
                descriptionResId = R.string.omr_feature_desc,
                icon = Icons.Default.DocumentScanner,
                route = ROUTE,
                requiredCapabilities = listOf(
                    Capability.MinSdk(24),
                    Capability.Camera,
                    Capability.MinRamGb(2f)
                )
            )
        )
    }
}
