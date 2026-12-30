package nl.xiro.xplorerv.ui

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.rules.ActivityScenarioRule

fun AndroidComposeTestRule<ActivityScenarioRule<nl.xiro.xplorerv.MainActivity>, nl.xiro.xplorerv.MainActivity>.scrollOptionsTo(tag: String) {
    onNodeWithTag("options-list").performScrollToNode(hasTestTag(tag))
}

fun AndroidComposeTestRule<ActivityScenarioRule<nl.xiro.xplorerv.MainActivity>, nl.xiro.xplorerv.MainActivity>.scrollAdvancedTo(tag: String) {
    onNodeWithTag("advanced-home").performScrollToNode(hasTestTag(tag))
}

fun AndroidComposeTestRule<ActivityScenarioRule<nl.xiro.xplorerv.MainActivity>, nl.xiro.xplorerv.MainActivity>.scrollHitBoxSettingsTo(tag: String) {
    onNodeWithTag("hitbox-settings").performScrollToNode(hasTestTag(tag))
}

fun AndroidComposeTestRule<ActivityScenarioRule<nl.xiro.xplorerv.MainActivity>, nl.xiro.xplorerv.MainActivity>.scrollCameraTo(tag: String) {
    onNodeWithTag("camera-flight-list").performScrollToNode(hasTestTag(tag))
}
