package com.maslul.app.ui.components

import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SingleChoiceSegmentedButtonRowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection

/**
 * A row of joined buttons, one of them picked. Made anew when the reading direction flips (picking Hebrew, or a
 * sheet opening in it: its window starts out left to right): the buttons would otherwise keep the outline they
 * were first drawn with, rounded on the wrong side.
 */
@Composable
fun SegmentedRow(modifier: Modifier = Modifier, content: @Composable SingleChoiceSegmentedButtonRowScope.() -> Unit) {
    key(LocalLayoutDirection.current) { SingleChoiceSegmentedButtonRow(modifier, content = content) }
}
