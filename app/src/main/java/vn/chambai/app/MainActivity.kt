package vn.chambai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import vn.chambai.app.ui.HomeScreen
import vn.chambai.core.capability.CapabilityChecker
import vn.chambai.core.ui.theme.ChamBaiTheme
import vn.chambai.feature.omr.OmrFeature
import vn.chambai.feature.omr.ui.OmrScreen
import vn.chambai.feature.omr.ui.answerkey.AnswerKeyEntryScreen
import vn.chambai.feature.omr.ui.answerkey.AnswerKeyListScreen
import vn.chambai.feature.omr.ui.history.HistoryScreen
import vn.chambai.feature.pdf.PdfGeneratorFeature
import vn.chambai.feature.pdf.ui.ExamDetailScreen
import vn.chambai.feature.pdf.ui.ExamHubScreen
import vn.chambai.feature.pdf.ui.ExamListScreen
import vn.chambai.feature.pdf.ui.ImportTemplatesScreen
import vn.chambai.feature.pdf.ui.PdfGeneratorScreen
import vn.chambai.feature.pdf.ui.QuestionBankScreen
import vn.chambai.feature.phieu.PhieuFeature
import vn.chambai.feature.phieu.ui.CustomPhieuBuilderScreen
import vn.chambai.feature.phieu.ui.PdfPreviewScreen
import vn.chambai.feature.phieu.ui.PhieuLibraryScreen
import vn.chambai.feature.backup.BackupFeature
import vn.chambai.feature.backup.ui.BackupScreen
import vn.chambai.feature.communitybank.CommunityBankFeature
import vn.chambai.feature.communitybank.ui.ContributeScreen
import vn.chambai.feature.communitybank.ui.PackDetailScreen
import vn.chambai.feature.communitybank.ui.PackListScreen
import vn.chambai.feature.copydetect.CopyDetectFeature
import vn.chambai.feature.copydetect.ui.PairCompareScreen
import vn.chambai.feature.copydetect.ui.SessionPickerScreen
import vn.chambai.feature.copydetect.ui.SuspiciousPairsScreen
import vn.chambai.feature.omr.ui.batch.BatchScanScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ChamBaiTheme {
                val nav = rememberNavController()
                val checker = remember { CapabilityChecker(applicationContext) }

                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            capabilityChecker = checker,
                            onFeatureClick = { route -> nav.navigate(route) }
                        )
                    }

                    // OMR — main scan screen
                    composable(OmrFeature.ROUTE) {
                        OmrScreen(
                            onBack = { nav.popBackStack() },
                            onManageKeys = { nav.navigate(OmrFeature.ROUTE_ANSWER_KEYS) },
                            onShowHistory = { nav.navigate(OmrFeature.ROUTE_HISTORY) }
                        )
                    }

                    // OMR — answer key list
                    composable(OmrFeature.ROUTE_ANSWER_KEYS) {
                        AnswerKeyListScreen(
                            onBack = { nav.popBackStack() },
                            onCreateNew = { nav.navigate(OmrFeature.ROUTE_ANSWER_KEY_ENTRY) },
                            onPickKey = { id ->
                                // TODO Sprint 4: select-and-return semantics. For now,
                                // tapping a key just opens it for editing.
                                nav.navigate(OmrFeature.answerKeyEditRoute(id))
                            },
                            onEditKey = { id ->
                                nav.navigate(OmrFeature.answerKeyEditRoute(id))
                            }
                        )
                    }

                    // OMR — create new answer key
                    composable(OmrFeature.ROUTE_ANSWER_KEY_ENTRY) {
                        AnswerKeyEntryScreen(
                            editingId = null,
                            onBack = { nav.popBackStack() },
                            onSaved = { nav.popBackStack() }
                        )
                    }

                    // OMR — edit existing answer key
                    composable(
                        route = OmrFeature.ROUTE_ANSWER_KEY_EDIT,
                        arguments = listOf(navArgument("id") { type = NavType.LongType })
                    ) { backstack ->
                        val id = backstack.arguments?.getLong("id") ?: 0L
                        AnswerKeyEntryScreen(
                            editingId = id,
                            onBack = { nav.popBackStack() },
                            onSaved = { nav.popBackStack() }
                        )
                    }

                    // OMR — grading history
                    composable(OmrFeature.ROUTE_HISTORY) {
                        HistoryScreen(onBack = { nav.popBackStack() })
                    }

                    composable(PhieuFeature.ROUTE) {
                        PhieuLibraryScreen(
                            onBack = { nav.popBackStack() },
                            onPickTemplate = { id -> nav.navigate(PhieuFeature.previewRoute(id)) },
                            onCreateCustom = { nav.navigate(PhieuFeature.ROUTE_CUSTOM_NEW) },
                            onEditCustom = { id -> nav.navigate(PhieuFeature.customEditRoute(id)) }
                        )
                    }
                    composable(
                        route = PhieuFeature.ROUTE_PREVIEW,
                        arguments = listOf(navArgument("id") { type = NavType.StringType })
                    ) { backstack ->
                        val id = backstack.arguments?.getString("id") ?: ""
                        PdfPreviewScreen(templateId = id, onBack = { nav.popBackStack() })
                    }
                    composable(PhieuFeature.ROUTE_CUSTOM_NEW) {
                        CustomPhieuBuilderScreen(
                            editingId = null,
                            onBack = { nav.popBackStack() }
                        )
                    }
                    composable(
                        route = PhieuFeature.ROUTE_CUSTOM_EDIT,
                        arguments = listOf(navArgument("id") { type = NavType.StringType })
                    ) { backstack ->
                        val id = backstack.arguments?.getString("id") ?: ""
                        CustomPhieuBuilderScreen(
                            editingId = id,
                            onBack = { nav.popBackStack() }
                        )
                    }
                    composable(PdfGeneratorFeature.ROUTE) {
                        ExamHubScreen(
                            onBack = { nav.popBackStack() },
                            onOpenBank = { nav.navigate(PdfGeneratorFeature.ROUTE_QUESTION_BANK) },
                            onOpenExams = { nav.navigate(PdfGeneratorFeature.ROUTE_EXAM_LIST) },
                            onCreateExam = { nav.navigate(PdfGeneratorFeature.ROUTE_EXAM_BUILDER) }
                        )
                    }
                    composable(PdfGeneratorFeature.ROUTE_EXAM_LIST) {
                        ExamListScreen(
                            onBack = { nav.popBackStack() },
                            onOpenExam = { id -> nav.navigate(PdfGeneratorFeature.examDetailRoute(id)) },
                            onCreateExam = { nav.navigate(PdfGeneratorFeature.ROUTE_EXAM_BUILDER) }
                        )
                    }
                    composable(
                        PdfGeneratorFeature.ROUTE_EXAM_DETAIL,
                        arguments = listOf(navArgument("id") { type = NavType.LongType })
                    ) { entry ->
                        val id = entry.arguments?.getLong("id") ?: 0L
                        ExamDetailScreen(
                            examId = id,
                            onBack = { nav.popBackStack() }
                        )
                    }
                    composable(PdfGeneratorFeature.ROUTE_EXAM_BUILDER) {
                        PdfGeneratorScreen(
                            onBack = { nav.popBackStack() },
                            onManageBank = { nav.navigate(PdfGeneratorFeature.ROUTE_QUESTION_BANK) },
                            onExamCreated = { id ->
                                // Pop the builder, then navigate to detail of the freshly-created exam.
                                nav.popBackStack()
                                nav.navigate(PdfGeneratorFeature.examDetailRoute(id))
                            }
                        )
                    }
                    composable(PdfGeneratorFeature.ROUTE_QUESTION_BANK) {
                        QuestionBankScreen(
                            onBack = { nav.popBackStack() },
                            onOpenTemplates = { nav.navigate(PdfGeneratorFeature.ROUTE_IMPORT_TEMPLATES) }
                        )
                    }
                    composable(PdfGeneratorFeature.ROUTE_IMPORT_TEMPLATES) {
                        ImportTemplatesScreen(onBack = { nav.popBackStack() })
                    }

                    composable(BackupFeature.ROUTE) {
                        BackupScreen(onBack = { nav.popBackStack() })
                    }

                    composable(OmrFeature.ROUTE_BATCH) {
                        BatchScanScreen(onBack = { nav.popBackStack() })
                    }

                    // Copy detection
                    composable(CopyDetectFeature.ROUTE) {
                        SessionPickerScreen(
                            onBack = { nav.popBackStack() },
                            onPickSession = { code -> nav.navigate(CopyDetectFeature.pairsRoute(code)) }
                        )
                    }
                    composable(
                        route = CopyDetectFeature.ROUTE_PAIRS,
                        arguments = listOf(navArgument("examCode") { type = NavType.StringType })
                    ) { entry ->
                        val code = entry.arguments?.getString("examCode") ?: ""
                        SuspiciousPairsScreen(
                            examCode = code,
                            onBack = { nav.popBackStack() },
                            onPickPair = { a, b -> nav.navigate(CopyDetectFeature.compareRoute(a, b)) }
                        )
                    }
                    composable(
                        route = CopyDetectFeature.ROUTE_COMPARE,
                        arguments = listOf(
                            navArgument("historyA") { type = NavType.LongType },
                            navArgument("historyB") { type = NavType.LongType }
                        )
                    ) { entry ->
                        val a = entry.arguments?.getLong("historyA") ?: 0L
                        val b = entry.arguments?.getLong("historyB") ?: 0L
                        PairCompareScreen(
                            historyA = a,
                            historyB = b,
                            onBack = { nav.popBackStack() }
                        )
                    }

                    // Community bank
                    composable(CommunityBankFeature.ROUTE) {
                        PackListScreen(
                            onBack = { nav.popBackStack() },
                            onPickPack = { id -> nav.navigate(CommunityBankFeature.detailRoute(id)) },
                            onContribute = { nav.navigate(CommunityBankFeature.ROUTE_CONTRIBUTE) }
                        )
                    }
                    composable(
                        route = CommunityBankFeature.ROUTE_DETAIL,
                        arguments = listOf(navArgument("packId") { type = NavType.StringType })
                    ) { entry ->
                        val id = entry.arguments?.getString("packId") ?: ""
                        PackDetailScreen(packId = id, onBack = { nav.popBackStack() })
                    }
                    composable(CommunityBankFeature.ROUTE_CONTRIBUTE) {
                        ContributeScreen(onBack = { nav.popBackStack() })
                    }
                }
            }
        }
    }
}
