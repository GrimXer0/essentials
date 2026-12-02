package com.sameerasw.essentials.domain

import com.sameerasw.essentials.domain.diy.Action
import com.sameerasw.essentials.domain.diy.Trigger
import com.sameerasw.essentials.domain.modes.ModeCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BroadcastTriggerTest {
    private val customAction = "com.example.ACTION_TRIGGER"

    @Test
    fun blankActionNeverMatches() {
        val trigger = Trigger.BroadcastIntent(action = "   ")
        assertFalse(trigger.matches(customAction))
        assertFalse(trigger.matches(""))
        assertFalse(trigger.matches(null))
    }

    @Test
    fun actionOnlyMatchesExactAction() {
        val trigger = Trigger.BroadcastIntent(action = customAction)
        assertTrue(trigger.matches(customAction))
        assertFalse(trigger.matches("com.example.OTHER"))
        assertFalse(trigger.matches(null))
    }

    @Test
    fun extraKeyRequiresExtraToBePresent() {
        val trigger = Trigger.BroadcastIntent(action = customAction, extraKey = "state")
        assertTrue(trigger.matches(customAction, hasExtra = true, actualExtraValue = "on"))
        assertTrue(trigger.matches(customAction, hasExtra = true, actualExtraValue = null))
        assertFalse(trigger.matches(customAction, hasExtra = false, actualExtraValue = null))
    }

    @Test
    fun extraKeyAndValueRequireExactMatch() {
        val trigger = Trigger.BroadcastIntent(action = customAction, extraKey = "mode", extraValue = "work")
        assertTrue(trigger.matches(customAction, hasExtra = true, actualExtraValue = "work"))
        assertFalse(trigger.matches(customAction, hasExtra = true, actualExtraValue = "home"))
        assertFalse(trigger.matches(customAction, hasExtra = false, actualExtraValue = "work"))
    }

    @Test
    fun whitespaceInConfiguredFieldsIsTrimmed() {
        val trigger = Trigger.BroadcastIntent(action = " $customAction ", extraKey = " key ", extraValue = " 42 ")
        assertTrue(trigger.matches(customAction, hasExtra = true, actualExtraValue = "42"))
        assertFalse(trigger.matches(customAction, hasExtra = true, actualExtraValue = "43"))
    }

    @Test
    fun modeBroadcastConditionWithoutOffProducesSingleOnAutomation() {
        val condition = ModeCondition.BroadcastIntent(onAction = customAction)
        assertNull(condition.offTrigger())
        val automations = condition.toAutomations(modeId = "work", key = "0:1")
        assertEquals(1, automations.size)
        assertEquals(Trigger.BroadcastIntent(action = customAction), automations[0].trigger)
        assertEquals(listOf(Action.ModeConditionChanged("work", "0:1", true)), automations[0].actionList)
    }

    @Test
    fun modeBroadcastConditionReusesOnActionAndKeyForOffExtraValue() {
        val condition =
            ModeCondition.BroadcastIntent(
                onAction = customAction,
                onExtraKey = "state",
                onExtraValue = "on",
                offExtraValue = "off",
            )
        assertEquals(
            Trigger.BroadcastIntent(action = customAction, extraKey = "state", extraValue = "off"),
            condition.offTrigger(),
        )
        val automations = condition.toAutomations(modeId = "work", key = "0:1")
        assertEquals(2, automations.size)
        assertEquals(listOf(Action.ModeConditionChanged("work", "0:1", true)), automations[0].actionList)
        assertEquals(listOf(Action.ModeConditionChanged("work", "0:1", false)), automations[1].actionList)
    }
}
