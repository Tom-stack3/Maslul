package com.maslul.app

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maslul.app.i18n.S
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Typing a search: each letter replaces the search before it, which isn't a failure, nor a search with no results. */
@RunWith(AndroidJUnit4::class)
class TypingFlowTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun nothingIsSaidToBeWrongWhileTyping() {
        rule.onNodeWithText(S.whereTo).performClick()
        "haifa".forEach { c ->
            rule.onNodeWithTag("field_to").performTextInput(c.toString())
            rule.waitForIdle()
            listOf(S.couldntSearch, S.noResults).forEach { t ->
                assertTrue("\"$t\" after typing $c", rule.onAllNodes(hasText(t)).fetchSemanticsNodes().isEmpty())
            }
        }
    }
}
