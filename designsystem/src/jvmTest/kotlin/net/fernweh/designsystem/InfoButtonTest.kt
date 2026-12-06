package net.fernweh.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class InfoButtonTest {
    @Test
    fun aLongTextScrollsSoItsEndIsReachableAtLargeText() = runComposeUiTest {
        val text = (1..40).joinToString("\n") { "Line $it" }
        setContent {
            MaterialTheme {
                Box(Modifier.size(320.dp, 400.dp)) {
                    InfoButton(title = "Pace", text = text, contentDescription = "Info", confirmLabel = "Close")
                }
            }
        }
        onNodeWithContentDescription("Info").performClick()
        onNodeWithText("Line 40", substring = true).performScrollTo().assertIsDisplayed()
    }
}
