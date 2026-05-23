package vn.chambai.core.navigation

/**
 * Central place where every feature module registers its [FeatureDescriptor].
 * The app module collects all descriptors at startup and renders the home grid.
 */
object FeatureRegistry {

    private val features = mutableListOf<FeatureDescriptor>()

    fun register(feature: FeatureDescriptor) {
        if (features.none { it.id == feature.id }) {
            features.add(feature)
        }
    }

    fun all(): List<FeatureDescriptor> = features.toList()

    fun findById(id: String): FeatureDescriptor? = features.find { it.id == id }
}
