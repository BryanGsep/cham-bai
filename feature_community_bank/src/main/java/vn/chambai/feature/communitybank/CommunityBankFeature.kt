package vn.chambai.feature.communitybank

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import vn.chambai.core.capability.Capability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry

object CommunityBankFeature {
    const val ROUTE = "community_bank"
    const val ROUTE_DETAIL = "community_bank/detail/{packId}"
    const val ROUTE_CONTRIBUTE = "community_bank/contribute"
    const val ID = "feature.community_bank"

    fun detailRoute(packId: String) = "community_bank/detail/$packId"

    fun register() {
        FeatureRegistry.register(
            FeatureDescriptor(
                id = ID,
                titleResId = R.string.community_bank_feature_title,
                descriptionResId = R.string.community_bank_feature_desc,
                icon = Icons.Default.Public,
                route = ROUTE,
                requiredCapabilities = listOf(
                    Capability.MinSdk(24),
                    Capability.Internet
                )
            )
        )
    }
}
