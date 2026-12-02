package com.sameerasw.essentials.domain

import com.sameerasw.essentials.domain.diy.Action
import com.sameerasw.essentials.domain.diy.ActionGsonAdapter
import org.junit.Assert.assertEquals
import org.junit.Test

class ActionListJsonTest {
    @Test
    fun listRoundTripKeepsOrderAndDuplicates() {
        val actions = listOf(Action.ToggleFlashlight, Action.ToggleFlashlight)
        assertEquals(actions, ActionGsonAdapter.listFromJson(ActionGsonAdapter.listToJson(actions)))
    }

    @Test
    fun unknownEntriesAreSkipped() {
        val json = """[{"type":"RemovedAction"},{"type":"ToggleFlashlight"}]"""
        assertEquals(listOf(Action.ToggleFlashlight), ActionGsonAdapter.listFromJson(json))
    }

    @Test
    fun invalidJsonGivesEmptyList() {
        assertEquals(emptyList<Action>(), ActionGsonAdapter.listFromJson("not json"))
    }

    @Test
    fun sendNotificationRoundTrip() {
        val actions = listOf(Action.SendNotification(notificationTitle = "Title", body = "Body", label = "Label"))
        assertEquals(actions, ActionGsonAdapter.listFromJson(ActionGsonAdapter.listToJson(actions)))
    }

    @Test
    fun sendNotificationMissingFieldsLoadEmpty() {
        val singleAction = ActionGsonAdapter.fromJson("""{"type":"SendNotification","title":"Hi"}""")
        assertEquals(Action.SendNotification(notificationTitle = "Hi", body = "", label = ""), singleAction)

        val json = """[{"type":"SendNotification","title":"Hi"}]"""
        val expected = listOf(Action.SendNotification(notificationTitle = "Hi", body = "", label = ""))
        assertEquals(expected, ActionGsonAdapter.listFromJson(json))
    }

    @Test
    fun runShellCommandRoundTrip() {
        val actions = listOf(Action.RunShellCommand(command = "settings put global airplane_mode_on 1", label = "Airplane"))
        assertEquals(actions, ActionGsonAdapter.listFromJson(ActionGsonAdapter.listToJson(actions)))
    }

    @Test
    fun runShellCommandMissingFieldsLoadEmpty() {
        val singleAction = ActionGsonAdapter.fromJson("""{"type":"RunShellCommand","command":"input keyevent 26"}""")
        assertEquals(Action.RunShellCommand(command = "input keyevent 26", label = ""), singleAction)
    }

    @Test
    fun sendIntentRoundTrip() {
        val actions =
            listOf(
                Action.SendIntent(
                    action = "com.example.DO_THING",
                    target = Action.IntentTarget.BROADCAST,
                    packageName = "com.example.app",
                    extras = listOf(Action.IntentExtra("state", "on")),
                    label = "Trigger app",
                ),
            )
        assertEquals(actions, ActionGsonAdapter.listFromJson(ActionGsonAdapter.listToJson(actions)))
    }

    @Test
    fun sendIntentMissingFieldsLoadDefaults() {
        val singleAction = ActionGsonAdapter.fromJson("""{"type":"SendIntent","action":"com.example.PING"}""")
        assertEquals(
            Action.SendIntent(
                action = "com.example.PING",
                target = Action.IntentTarget.BROADCAST,
                packageName = "",
                className = "",
                dataUri = "",
                extras = emptyList(),
                label = "",
            ),
            singleAction,
        )
    }

    @Test
    fun playMediaFromAppRoundTrip() {
        val actions =
            listOf(
                Action.PlayMediaFromApp(
                    packageName = "com.spotify.music",
                    appName = "Spotify",
                    launchIfInactive = true,
                ),
            )
        assertEquals(actions, ActionGsonAdapter.listFromJson(ActionGsonAdapter.listToJson(actions)))
    }
}
