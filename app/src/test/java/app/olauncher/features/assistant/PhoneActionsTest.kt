package app.olauncher.features.assistant

import app.olauncher.features.assistant.domain.Panel
import app.olauncher.features.assistant.domain.Panels
import app.olauncher.features.assistant.domain.PhoneAction
import app.olauncher.features.assistant.domain.PhoneActions
import app.olauncher.features.assistant.domain.PhoneActions.InstalledApp
import app.olauncher.features.assistant.domain.Tools
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneActionsTest {
    private fun parse(tool: String, json: String) = PhoneActions.parse(tool, JSONObject(json))

    @Test fun offeredWithTheOtherTools() {
        val names = Tools.ALL.map { it.name }
        PhoneAction.Kind.entries.forEach { assertTrue(it.tool in names) }
        assertEquals(names.size, names.distinct().size)
        assertTrue(Tools.GUIDE.contains("draft calls"))
    }

    @Test fun timersAndAlarms() {
        assertEquals("300", parse("set_timer", """{"seconds":300,"label":"Pasta"}""").getOrThrow().arg("seconds"))
        assertTrue(parse("set_timer", """{"seconds":0}""").isFailure)
        assertTrue(parse("set_timer", """{"seconds":90000}""").isFailure)
        assertTrue(parse("set_timer", """{}""").isFailure)

        val alarm = parse("set_alarm", """{"time":"6:45","days":["mon","Friday","mon","xyz"]}""").getOrThrow()
        assertEquals("6", alarm.arg("hour")); assertEquals("45", alarm.arg("minutes")); assertEquals("2,6", alarm.arg("days"))
        assertTrue(alarm.simple)
        assertEquals(7 to 0, PhoneActions.parseTime("7"))
        assertEquals(19 to 30, PhoneActions.parseTime("19.30"))
        assertNull(PhoneActions.parseTime("25:00"))
        assertNull(PhoneActions.parseTime("7pm"))
    }

    @Test fun peopleAreOnlyEverDrafts() {
        val call = parse("call_number", """{"number":"+44 (20) 7946-0000"}""").getOrThrow()
        assertEquals("+442079460000", call.arg("number"))
        assertFalse(call.simple)
        // a name where the number goes is a contact to look up; digits that aren't a number stay an error
        assertEquals("Mom", parse("call_number", """{"number":"Mom"}""").getOrThrow().arg("contact"))
        assertEquals("Sara", parse("call_number", """{"contact":"Sara"}""").getOrThrow().arg("contact"))
        assertTrue(parse("call_number", """{}""").isFailure)
        assertEquals("Sara", parse("write_email", """{"to":"Sara","body":"Hi"}""").getOrThrow().arg("contact"))
        assertEquals("", parse("write_email", """{"to":"sara@example.com","body":"Hi"}""").getOrThrow().arg("contact"))
        assertTrue(parse("call_number", """{"number":"12"}""").isFailure)
        assertTrue(parse("call_number", """{"number":"12+34"}""").isFailure)

        val text = parse("write_text_message", """{"message":"Running late"}""").getOrThrow()
        assertEquals("", text.arg("number")); assertFalse(text.simple)
        assertEquals("abc", parse("write_text_message", """{"number":"abc","message":"hi"}""").getOrThrow().arg("contact"))
        assertTrue(parse("write_text_message", """{"number":"12","message":"hi"}""").isFailure)
        assertTrue(parse("write_text_message", """{"number":"0712345678"}""").isFailure)

        assertFalse(parse("write_email", """{"to":"sara@example.com","subject":"Notes"}""").getOrThrow().simple)
        assertTrue(parse("write_email", """{"to":"sara@localhost","body":"x"}""").isFailure)
        assertTrue(parse("write_email", """{"to":"sara@example.com"}""").isFailure)
    }

    @Test fun placesSettingsAndFlashlight() {
        val nav = parse("navigate_to", """{"destination":"King's Cross","mode":"train"}""").getOrThrow()
        assertEquals("transit", nav.arg("mode"))
        assertEquals("drive", parse("navigate_to", """{"destination":"Leeds"}""").getOrThrow().arg("mode"))
        assertTrue(PhoneActions.directionsUrl("King's Cross", "walk").contains("destination=King%27s+Cross&travelmode=walking"))

        assertEquals("wifi", parse("open_phone_settings", """{"page":"Wi-Fi"}""").getOrThrow().arg("page"))
        assertEquals("airplane", PhoneActions.settingsPage("flight mode"))
        assertTrue(parse("open_phone_settings", """{"page":"kernel"}""").isFailure)

        assertEquals("false", parse("flashlight", """{"on":false}""").getOrThrow().arg("on"))
        assertTrue(parse("flashlight", """{}""").isFailure)
        assertTrue(parse("unknown_tool", """{}""").isFailure)
    }

    @Test fun matchesTheAppMeant() {
        val apps = listOf(
            InstalledApp("Camera", "com.android.camera2"), InstalledApp("Camera Go", "com.x.cameago"),
            InstalledApp("Spotify: Music and Podcasts", "com.spotify.music"), InstalledApp("WhatsApp", "com.whatsapp"),
            InstalledApp("Google Maps", "com.google.android.apps.maps"), InstalledApp("Messages", "com.google.android.apps.messaging"),
        )
        assertEquals("com.android.camera2", PhoneActions.matchApp("camera", apps)?.packageName)
        assertEquals("com.spotify.music", PhoneActions.matchApp("Spotify", apps)?.packageName)
        assertEquals("com.whatsapp", PhoneActions.matchApp("the whatsapp app", apps)?.packageName)
        assertEquals("com.google.android.apps.maps", PhoneActions.matchApp("maps", apps)?.packageName)
        assertNull(PhoneActions.matchApp("Telegram", apps))
        assertEquals(listOf("Camera", "Camera Go"), PhoneActions.similarApps("Cam", apps))
    }

    @Test fun cardsRoundTrip() {
        val a = parse("write_text_message", """{"number":"0712 345 678","message":"On my way"}""").getOrThrow()
        val result = JSONObject().put("action", a.encode()).put("result", "Ready").toString()
        val panel = Panels.fromTool("write_text_message", result)
        assertEquals(Panel.Action(a), panel)
        assertEquals(listOf(panel), Panels.decode(Panels.encode(listOf(panel!!))))
        assertNull(Panels.fromTool("flashlight", """{"result":"The flashlight is on."}"""))
        assertNull(Panels.fromTool("open_app", """{"error":"No app called \"x\""}"""))
        assertTrue(JSONArray(Panels.encode(listOf(panel))).getJSONObject(0).getString("type") == "action")
    }

    @Test fun recognisesRequestsButNotQuestions() {
        listOf(
            "open spotify", "Launch the camera app", "set a timer for 10 minutes", "wake me up at 6:30", "call mom",
            "Text Sara that I'm late", "email +44 7946", "turn on the flashlight", "take me to the airport", "wifi settings",
            "تایمر ۵ دقیقه بذار", "به مامان زنگ بزن",
        ).forEach { assertTrue(it, Tools.wantsTools(it)) }
        listOf(
            "what is text classification?", "how do call options work", "explain PINNs", "open questions in quantum gravity research today",
            "why do alarms clocks tick", "email etiquette tips",
        ).forEach { assertFalse(it, PhoneActions.wantsAction(it)) }
    }
}
