package vn.chambai.core.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager

/**
 * Clear focus (and dismiss the IME) when the user taps an area of this composable
 * that is not consumed by a child gesture detector (e.g. a TextField or a clickable).
 *
 * For taps that ARE consumed by children (clickable items, buttons), call
 * `LocalFocusManager.current.clearFocus()` inside that handler manually.
 */
fun Modifier.dismissKeyboardOnTap(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    pointerInput(Unit) {
        detectTapGestures(onTap = { focusManager.clearFocus() })
    }
}
