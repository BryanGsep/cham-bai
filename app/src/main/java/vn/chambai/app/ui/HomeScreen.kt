package vn.chambai.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.chambai.app.R
import vn.chambai.core.capability.CapabilityChecker
import vn.chambai.core.capability.CapabilityResult
import vn.chambai.core.capability.MissingCapability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry
import vn.chambai.core.ui.components.CapabilityRequirementDialog
import vn.chambai.core.ui.components.FeatureCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    capabilityChecker: CapabilityChecker,
    onFeatureClick: (route: String) -> Unit
) {
    val features = remember { FeatureRegistry.all() }

    var dialogState by remember {
        mutableStateOf<Pair<FeatureDescriptor, List<MissingCapability>>?>(null)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.home_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = stringResource(R.string.home_subtitle),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                items(features, key = { it.id }) { feature ->
                    val result = capabilityChecker.check(feature.requiredCapabilities)
                    val available = result is CapabilityResult.Available

                    FeatureCard(
                        title = stringResource(feature.titleResId),
                        description = stringResource(feature.descriptionResId),
                        icon = feature.icon,
                        available = available,
                        onClick = {
                            if (available) {
                                onFeatureClick(feature.route)
                            } else {
                                val missing = (result as CapabilityResult.Unavailable).missing
                                dialogState = feature to missing
                            }
                        }
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }

            dialogState?.let { (feature, missing) ->
                CapabilityRequirementDialog(
                    featureTitle = stringResource(feature.titleResId),
                    missing = missing,
                    onDismiss = { dialogState = null }
                )
            }
        }
    }
}
