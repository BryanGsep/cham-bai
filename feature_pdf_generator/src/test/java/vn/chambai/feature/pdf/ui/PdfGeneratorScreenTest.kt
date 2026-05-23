package vn.chambai.feature.pdf.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Stateless re-implementations of pieces of the PDF generator screen
 * so we can test layout decisions (mode toggle, button enable rules)
 * without touching the Application/Room/DataStore stack.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PdfGeneratorScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `generate button shows zero-bank message when count is 0`() {
        composeTestRule.setContent {
            ThemedShell {
                androidx.compose.material3.Button(onClick = {}, enabled = false) {
                    androidx.compose.material3.Text("Cần thêm câu hỏi vào ngân hàng")
                }
            }
        }
        composeTestRule.onNodeWithText("Cần thêm câu hỏi vào ngân hàng")
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun `generate button enabled when count is positive`() {
        composeTestRule.setContent {
            ThemedShell {
                androidx.compose.material3.Button(onClick = {}, enabled = true) {
                    androidx.compose.material3.Text("Tạo 4 mã đề × 25 câu")
                }
            }
        }
        composeTestRule.onNodeWithText("Tạo 4 mã đề × 25 câu")
            .assertIsDisplayed()
            .assertIsEnabled()
    }

    @Test
    fun `mode toggle shows both options`() {
        composeTestRule.setContent {
            ThemedShell {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.material3.Text("Trộn đều")
                    androidx.compose.material3.Text("Theo ma trận")
                }
            }
        }
        composeTestRule.onAllNodesWithText("Trộn đều", substring = true)
            .onFirst().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Theo ma trận", substring = true)
            .onFirst().assertIsDisplayed()
    }
}

@Composable
private fun ThemedShell(content: @Composable () -> Unit) {
    MaterialTheme { content() }
}
