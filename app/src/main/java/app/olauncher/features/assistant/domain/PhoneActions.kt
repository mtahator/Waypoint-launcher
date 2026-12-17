package app.olauncher.features.assistant.domain

import org.json.JSONArray
import org.json.JSONObject

/**
 * Things the assistant can do on the phone: open an app, set a timer or alarm, start directions, open a
 * settings page, turn the flashlight on or off, and draft a call, text or email.
 *
 * Nothing here reaches another person by itself: calls open the dialer with the number filled in, texts and
 * emails open as drafts, and the user presses Call or Send. Simple actions (apps, timers, alarms, directions,
 * settings) may run as soon as the answer is shown when the user allows it; every action also leaves a
 * button under the answer. Definitions, parsing and matching are pure.
 */
data class PhoneAction(val kind: Kind, val args: Map<String, String>) {

    enum class Kind(val tool: String) {
        OPEN_APP("open_app"),
        TIMER("set_timer"),
        ALARM("set_alarm"),
        NAVIGATE("navigate_to"),
        SETTINGS("open_phone_settings"),
        FLASHLIGHT("flashlight"),
        CALL("call_number"),
        TEXT("write_text_message"),
        EMAIL("write_email");

        companion object {
            fun of(tool: String): Kind? = entries.firstOrNull { it.tool == tool }
        }
    }

    /** Runs without a tap (when the user allows it): only actions that start nothing towards other people. */
    val simple get() = kind in SIMPLE

    fun arg(name: String) = args[name].orEmpty()

    fun encode(): JSONObject = JSONObject().put("kind", kind.name).put("args", JSONObject(args))

    companion object {
        private val SIMPLE = setOf(Kind.OPEN_APP, Kind.TIMER, Kind.ALARM, Kind.NAVIGATE, Kind.SETTINGS)

        fun decode(o: JSONObject?): PhoneAction? = runCatching {
            val kind = Kind.valueOf(o!!.getString("kind"))
            val a = o.optJSONObject("args") ?: JSONObject()
            PhoneAction(kind, a.keys().asSequence().associateWith { a.optString(it) })
        }.getOrNull()
    }
}

object PhoneActions {

    /** Settings pages the assistant can open, with words people use for them. */
    val SETTINGS_PAGES = listOf(
        "wifi", "internet", "bluetooth", "mobile_data", "airplane", "hotspot", "nfc", "volume", "sound",
        "display", "battery", "location", "notifications", "do_not_disturb", "apps", "storage",
        "accessibility", "date_time", "language", "security", "default_apps", "this_app", "settings",
    )

    val ALL: List<ToolSpec> = listOf(
        ToolSpec(PhoneAction.Kind.OPEN_APP.tool, "Open an app installed on the phone, by its name.",
            schema(props("app" to str("The app's name as the user says it, e.g. \"Spotify\", \"camera\", \"WhatsApp\"")), "app")),
        ToolSpec(PhoneAction.Kind.TIMER.tool, "Start a countdown timer in the phone's clock app.",
            schema(props(
                "seconds" to JSONObject().put("type", "integer").put("description", "Length in seconds, e.g. 300 for 5 minutes (max 24 h)"),
                "label" to str("Optional name, e.g. \"Pasta\""),
            ), "seconds")),
        ToolSpec(PhoneAction.Kind.ALARM.tool, "Set an alarm in the phone's clock app.",
            schema(props(
                "time" to str("24-hour local time HH:MM, e.g. 06:45"),
                "label" to str("Optional name"),
                "days" to JSONObject().put("type", "array").put("items", JSONObject().put("type", "string"))
                    .put("description", "Optional repeat days: mon, tue, wed, thu, fri, sat, sun"),
            ), "time")),
        ToolSpec(PhoneAction.Kind.NAVIGATE.tool, "Start turn-by-turn directions to a place in the maps app.",
            schema(props(
                "destination" to str("Place or address"),
                "mode" to str("drive, walk, cycle or transit (default drive)"),
            ), "destination")),
        ToolSpec(PhoneAction.Kind.SETTINGS.tool, "Open a page of the phone's Settings (apps can't switch Wi-Fi, Bluetooth and so on by themselves; this opens the switch for the user).",
            schema(props("page" to JSONObject().put("type", "string").put("enum", JSONArray(SETTINGS_PAGES))
                .put("description", "Which page; this_app is Waypoint's own app info")), "page")),
        ToolSpec(PhoneAction.Kind.FLASHLIGHT.tool, "Turn the phone's flashlight (torch) on or off.",
            schema(props("on" to JSONObject().put("type", "boolean").put("description", "true to turn it on, false to turn it off")), "on")),
        ToolSpec(PhoneAction.Kind.CALL.tool, "Open the dialer with a number filled in; the user presses Call. Give either a number " +
            "or a contact name (looked up in the phone's contacts).",
            schema(props(
                "number" to str("Phone number, e.g. +44 20 7946 0000"),
                "contact" to str("Or a name from the user's contacts, e.g. \"Sara\", \"mom\""),
            ))),
        ToolSpec(PhoneAction.Kind.TEXT.tool, "Write a text message (SMS) as a draft in the messaging app; the user presses Send.",
            schema(props(
                "message" to str("The message text, written as the user would send it"),
                "number" to str("Recipient's phone number"),
                "contact" to str("Or the recipient's name from the user's contacts; omit both to let the user pick"),
            ), "message")),
        ToolSpec(PhoneAction.Kind.EMAIL.tool, "Write an email as a draft in the email app; the user presses Send.",
            schema(props(
                "to" to str("Recipient address; omit to let the user choose"),
                "contact" to str("Or the recipient's name from the user's contacts"),
                "subject" to str("Subject line"),
                "body" to str("The email text"),
            ))),
    )

    const val GUIDE = "You can act on the phone: open apps, set timers and alarms, start directions, open a Settings page, " +
        "turn the flashlight on or off, and draft calls, texts and emails (to a number, an address, or a contact by name). When the user asks you to do one of these, call the " +
        "tool instead of explaining how. Calls, texts and emails only open as drafts: say that the user still presses Call or Send. " +
        "A button for each action appears under your answer, so keep the reply to one short line."

    fun isAction(tool: String) = PhoneAction.Kind.of(tool) != null

    fun status(tool: String, args: JSONObject): String? = when (PhoneAction.Kind.of(tool)) {
        PhoneAction.Kind.OPEN_APP -> "Opening ${args.optString("app").ifBlank { "the app" }}…"
        PhoneAction.Kind.TIMER -> "Setting a timer…"
        PhoneAction.Kind.ALARM -> "Setting an alarm…"
        PhoneAction.Kind.NAVIGATE -> "Getting directions…"
        PhoneAction.Kind.SETTINGS -> "Opening Settings…"
        PhoneAction.Kind.FLASHLIGHT -> "Switching the flashlight…"
        PhoneAction.Kind.CALL -> "Preparing the call…"
        PhoneAction.Kind.TEXT -> "Writing the message…"
        PhoneAction.Kind.EMAIL -> "Writing the email…"
        null -> null
    }

    /** Requests that are about doing something on the phone, so no web search is needed first. */
    private val INTENT = Regex(
        // "open spotify", "launch the camera app": a short request that is only the app's name
        """^\s*(please\s+)?(open|launch)\s+(the\s+)?[\p{L}\p{N} .'&+-]{1,30}?(\s+app)?\s*[.!]?\s*$""" +
            // "call mom", "text +44…", "email Sara": a person or number right after the verb (not "text classification")
            """|^\s*(please\s+)?(call|ring|dial|text|sms|email|e-mail)\s+(\+?\d|my\b|mom\b|mum\b|dad\b|him\b|her\b|them\b|(?-i:[A-Z]))""" +
            """|\b(set (an? |the |my )?(timer|alarm)|timer for|alarm (for|at)|wake me up|flashlight|torch|navigate to|take me to|""" +
            """turn (on|off) (the |my )?(wifi|wi-fi|bluetooth|hotspot|location)|(wifi|wi-fi|bluetooth|battery|display|sound|location) settings)\b""" +
            """|باز کن|بازکن|تایمر|آلارم|زنگ بزن|زنگ بزنم|پیامک|پیام بده|ایمیل بزن|ایمیل بنویس|چراغ قوه|چراغ‌قوه|مسیریابی|منو ببر|بیدارم کن""",
        RegexOption.IGNORE_CASE,
    )

    fun wantsAction(text: String) = INTENT.containsMatchIn(text)

    /** Validates a tool call into an action, or explains what's missing (sent back to the model). */
    fun parse(tool: String, a: JSONObject): Result<PhoneAction> = runCatching {
        val kind = PhoneAction.Kind.of(tool) ?: error("Unknown action $tool")
        fun s(name: String) = a.optString(name).trim()
        val args: Map<String, String> = when (kind) {
            PhoneAction.Kind.OPEN_APP -> mapOf("app" to s("app").ifBlank { error("Say which app to open") })
            PhoneAction.Kind.TIMER -> {
                val seconds = a.optDouble("seconds", Double.NaN).takeIf { !it.isNaN() }?.toLong() ?: error("Say how long the timer is, in seconds")
                require(seconds in 1..86_400) { "A timer can be 1 second to 24 hours" }
                mapOf("seconds" to seconds.toString(), "label" to s("label"))
            }
            PhoneAction.Kind.ALARM -> {
                val (h, m) = parseTime(s("time")) ?: error("Give the alarm time as HH:MM (24-hour)")
                val days = a.optJSONArray("days")?.let { arr -> (0 until arr.length()).mapNotNull { dayNumber(arr.optString(it)) } }.orEmpty().distinct().sorted()
                mapOf("hour" to h.toString(), "minutes" to m.toString(), "label" to s("label"), "days" to days.joinToString(","))
            }
            PhoneAction.Kind.NAVIGATE -> mapOf(
                "destination" to s("destination").ifBlank { error("Say where to") },
                "mode" to normalizeMode(s("mode")),
            )
            PhoneAction.Kind.SETTINGS -> mapOf("page" to (settingsPage(s("page")) ?: error("Unknown settings page; use one of ${SETTINGS_PAGES.joinToString()}")))
            PhoneAction.Kind.FLASHLIGHT -> mapOf("on" to (if (a.has("on")) a.optBoolean("on") else error("Say on or off")).toString())
            PhoneAction.Kind.CALL -> {
                val (number, contact) = numberOrContact(s("number"), s("contact"))
                require(number.isNotEmpty() || contact.isNotEmpty()) { "Give a phone number or a contact name" }
                mapOf("number" to number, "contact" to contact)
            }
            PhoneAction.Kind.TEXT -> {
                val (number, contact) = numberOrContact(s("number"), s("contact"))
                mapOf("number" to number, "contact" to contact, "message" to s("message").ifBlank { error("Write the message text") })
            }
            PhoneAction.Kind.EMAIL -> {
                // a name in "to" (no @) is a contact to look up
                val to = s("to").takeIf { it.contains('@') }.orEmpty()
                val contact = s("contact").ifBlank { s("to").takeIf { !it.contains('@') }.orEmpty() }
                require(to.isBlank() || EMAIL.matches(to)) { "That isn't an email address" }
                require(s("subject").isNotBlank() || s("body").isNotBlank()) { "Write a subject or a body" }
                mapOf("to" to to, "contact" to contact, "subject" to s("subject"), "body" to s("body"))
            }
        }
        PhoneAction(kind, args)
    }

    // ---- values

    /**
     * A number, or a contact name to look up. Models often put a name in "number" ("call mom"): with no digits
     * it's taken as the contact. Digits that don't make a number are an error, never guessed.
     */
    private fun numberOrContact(number: String, contact: String): Pair<String, String> = when {
        number.isBlank() -> "" to contact
        number.none { it.isDigit() } -> "" to contact.ifBlank { number }
        else -> (cleanNumber(number) ?: error("That isn't a phone number. Ask the user for the number, or give a contact name.")) to ""
    }

    private val EMAIL = Regex("""[^@\s,;]+@[^@\s,;]+\.[^@\s,;]+""")

    /** Digits, spaces and the usual punctuation; at least three digits. The result keeps + * # and digits. */
    fun cleanNumber(s: String): String? {
        val t = s.trim()
        if (t.isEmpty() || !t.all { it.isDigit() || it in "+-() .*#/" }) return null
        val out = t.filter { it.isDigit() || it in "+*#" }
        return out.takeIf { o -> o.count { it.isDigit() } >= 3 && o.lastIndexOf('+') <= 0 }
    }

    fun parseTime(s: String): Pair<Int, Int>? {
        val m = Regex("""^\s*(\d{1,2})[:.h](\d{2})\s*$""").find(s) ?: Regex("""^\s*(\d{1,2})\s*$""").find(s) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues.getOrNull(2)?.takeIf { it.isNotEmpty() }?.toInt() ?: 0
        return if (h in 0..23 && min in 0..59) h to min else null
    }

    /** java.util.Calendar day numbers: Sunday = 1 … Saturday = 7. */
    fun dayNumber(s: String): Int? = when (s.trim().lowercase().take(3)) {
        "sun" -> 1; "mon" -> 2; "tue" -> 3; "wed" -> 4; "thu" -> 5; "fri" -> 6; "sat" -> 7
        else -> null
    }

    fun normalizeMode(s: String): String = when (s.lowercase()) {
        "walk", "walking", "foot" -> "walk"
        "cycle", "cycling", "bike", "bicycle" -> "cycle"
        "transit", "bus", "train", "public transport", "public" -> "transit"
        else -> "drive"
    }

    fun settingsPage(s: String): String? {
        val t = s.trim().lowercase().replace(Regex("[\\s-]+"), "_")
        return when (t) {
            in SETTINGS_PAGES -> t
            "wi_fi", "wlan" -> "wifi"
            "data", "cellular", "mobile_network", "network" -> "mobile_data"
            "airplane_mode", "flight_mode", "aeroplane" -> "airplane"
            "tethering" -> "hotspot"
            "dnd" -> "do_not_disturb"
            "brightness", "screen" -> "display"
            "gps" -> "location"
            "applications" -> "apps"
            "time", "date" -> "date_time"
            "languages" -> "language"
            "waypoint", "app_info" -> "this_app"
            else -> null
        }
    }

    /** Google Maps directions; the maps app opens it when installed, a browser otherwise. */
    fun directionsUrl(destination: String, mode: String): String =
        "https://www.google.com/maps/dir/?api=1&destination=" + java.net.URLEncoder.encode(destination, "UTF-8") + "&travelmode=" +
            when (mode) { "walk" -> "walking"; "cycle" -> "bicycling"; "transit" -> "transit"; else -> "driving" } + "&dir_action=navigate"

    // ---- apps

    data class InstalledApp(val label: String, val packageName: String)

    /**
     * The installed app the user most likely means: an exact name, then a name that starts with the words,
     * then one that contains them, then the package name. Null when nothing is close.
     */
    fun matchApp(query: String, apps: List<InstalledApp>): InstalledApp? {
        val q = simplify(query).removePrefix("the ").removeSuffix(" app").trim()
        if (q.isEmpty()) return null
        fun score(a: InstalledApp): Int {
            val l = simplify(a.label)
            return when {
                l == q -> 100
                l.startsWith(q) -> 80 - (l.length - q.length).coerceAtMost(30)
                l.split(' ').any { it == q } -> 60
                l.contains(q) -> 50 - (l.length - q.length).coerceAtMost(30)
                q.length >= 4 && a.packageName.lowercase().contains(q.replace(" ", "")) -> 30
                else -> 0
            }
        }
        return apps.map { it to score(it) }.filter { it.second > 0 }.maxWithOrNull(compareBy<Pair<InstalledApp, Int>> { it.second }.thenBy { -it.first.label.length })?.first
    }

    /** A few names like [query], for "no app called …" replies. */
    fun similarApps(query: String, apps: List<InstalledApp>, max: Int = 5): List<String> {
        val q = simplify(query)
        val letters = q.take(2)
        return apps.map { it.label }.distinct().filter { simplify(it).startsWith(letters) }.sortedBy { it.length }.take(max)
    }

    private fun simplify(s: String) = s.lowercase().trim().replace(Regex("[^\\p{L}\\p{N} ]+"), "").replace(Regex("\\s+"), " ")

    // ---- schema helpers

    private fun str(desc: String) = JSONObject().put("type", "string").put("description", desc)
    private fun props(vararg p: Pair<String, JSONObject>) = JSONObject().apply { p.forEach { (k, v) -> put(k, v) } }
    private fun schema(props: JSONObject, vararg required: String) =
        JSONObject().put("type", "object").put("properties", props).put("required", JSONArray(required.toList()))
}
