package vn.chambai.feature.phieu

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryBooks
import vn.chambai.core.capability.Capability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry

object PhieuFeature {
    const val ROUTE = "phieu_library"
    const val ROUTE_PREVIEW = "phieu_library/preview/{id}"
    const val ROUTE_CUSTOM_NEW = "phieu_library/custom/new"
    const val ROUTE_CUSTOM_EDIT = "phieu_library/custom/edit/{id}"
    const val ID = "feature.phieu_library"

    fun previewRoute(id: String): String = "phieu_library/preview/$id"
    fun customEditRoute(id: String): String = "phieu_library/custom/edit/$id"

    fun register() {
        FeatureRegistry.register(
            FeatureDescriptor(
                id = ID,
                titleResId = R.string.phieu_feature_title,
                descriptionResId = R.string.phieu_feature_desc,
                icon = Icons.Default.LibraryBooks,
                route = ROUTE,
                requiredCapabilities = listOf(
                    Capability.MinSdk(24)
                )
            )
        )
    }
}
