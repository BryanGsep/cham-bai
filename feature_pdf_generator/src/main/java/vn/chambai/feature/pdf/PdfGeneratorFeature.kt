package vn.chambai.feature.pdf

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import vn.chambai.core.capability.Capability
import vn.chambai.core.navigation.FeatureDescriptor
import vn.chambai.core.navigation.FeatureRegistry

object PdfGeneratorFeature {
    /** Hub landing — the new "Quản lý đề thi" home. */
    const val ROUTE = "pdf_generator"
    const val ROUTE_QUESTION_BANK = "pdf_generator/bank"
    const val ROUTE_IMPORT_TEMPLATES = "pdf_generator/templates"
    const val ROUTE_EXAM_LIST = "pdf_generator/exams"
    const val ROUTE_EXAM_BUILDER = "pdf_generator/builder"
    const val ROUTE_EXAM_DETAIL = "pdf_generator/exam/{id}"
    fun examDetailRoute(id: Long) = "pdf_generator/exam/$id"
    const val ID = "feature.pdf_generator"

    fun register() {
        FeatureRegistry.register(
            FeatureDescriptor(
                id = ID,
                titleResId = R.string.pdf_feature_title,
                descriptionResId = R.string.pdf_feature_desc,
                icon = Icons.Default.Shuffle,
                route = ROUTE,
                requiredCapabilities = listOf(
                    Capability.MinSdk(24)
                )
            )
        )
    }
}
