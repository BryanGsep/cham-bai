package vn.chambai.feature.backup

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import vn.chambai.core.capability.Capability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry

object BackupFeature {
    const val ROUTE = "backup"
    const val ID = "feature.backup"

    fun register() {
        FeatureRegistry.register(
            FeatureDescriptor(
                id = ID,
                titleResId = R.string.backup_feature_title,
                descriptionResId = R.string.backup_feature_desc,
                icon = Icons.Default.CloudDone,
                route = ROUTE,
                requiredCapabilities = listOf(Capability.MinSdk(24))
            )
        )
    }
}
