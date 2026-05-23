package vn.chambai.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end navigation tests that need a real Android runtime. Runs
 * via `./gradlew :app:connectedDebugAndroidTest` against an emulator
 * or attached device.
 *
 * Each test starts at MainActivity, navigates into a feature, and
 * confirms the destination screen rendered. Catches:
 *   - Broken NavHost routes
 *   - Missing feature registrations
 *   - Activity-level crashes that unit tests can't see
 */
@RunWith(AndroidJUnit4::class)
class MainNavigationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun home_screen_shows_app_title() {
        composeTestRule.onNodeWithText("ChấmBài").assertIsDisplayed()
    }

    @Test
    fun home_screen_lists_omr_feature() {
        composeTestRule.onAllNodesWithText("Chấm trắc nghiệm", substring = true)
            .onFirst().assertIsDisplayed()
    }

    @Test
    fun home_screen_lists_phieu_library_feature() {
        composeTestRule.onAllNodesWithText("Thư viện phiếu", substring = true)
            .onFirst().assertIsDisplayed()
    }

    @Test
    fun home_screen_lists_pdf_generator_feature() {
        composeTestRule.onAllNodesWithText("Trộn đề", substring = true)
            .onFirst().assertIsDisplayed()
    }

    @Test
    fun tapping_omr_opens_omr_screen() {
        composeTestRule.onAllNodesWithText("Chấm trắc nghiệm", substring = true)
            .onFirst().performClick()
        composeTestRule.waitForIdle()
        // OmrScreen TopAppBar title
        composeTestRule.onAllNodesWithText("Chấm trắc nghiệm")
            .onFirst().assertIsDisplayed()
    }

    @Test
    fun back_button_returns_to_home() {
        composeTestRule.onAllNodesWithText("Chấm trắc nghiệm", substring = true)
            .onFirst().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Quay lại").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("ChấmBài").assertIsDisplayed()
    }
}
