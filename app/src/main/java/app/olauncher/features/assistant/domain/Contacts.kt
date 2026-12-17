package app.olauncher.features.assistant.domain

import org.json.JSONArray
import org.json.JSONObject

/** One person from the phone's contacts: their name, nicknames, numbers and email addresses. */
data class Contact(
    val id: Long,
    val name: String,
    val phones: List<Entry> = emptyList(),
    val emails: List<Entry> = emptyList(),
    val nicknames: List<String> = emptyList(),
) {
    /** A number or address with its label ("mobile", "work"…) and whether the user made it the default. */
    data class Entry(val value: String, val label: String = "", val primary: Boolean = false)
}

/**
 * Finding the contact the user means ("Sara", "mom", "Dr. Patel") and the number or address to use. Pure.
 * Only the few contacts that match are ever handed to the model, never the whole address book.
 */
object Contacts {
    const val TOOL = "find_contact"

    val SPEC = ToolSpec(TOOL, "Look up a person in the phone's contacts by name or nickname (e.g. \"Sara\", \"mom\"): " +
        "their phone numbers and email addresses. call_number, write_text_message and write_email also take a contact name directly.",
        JSONObject().put("type", "object")
            .put("properties", JSONObject().put("name", JSONObject().put("type", "string").put("description", "The name as the user says it")))
            .put("required", JSONArray(listOf("name"))))

    /** Words for family members, matched against names and nicknames saved for them. */
    private val RELATIONS = listOf(
        setOf("mom", "mum", "mother", "mommy", "mummy", "mama", "maman", "مامان", "مادر"),
        setOf("dad", "father", "daddy", "papa", "baba", "بابا", "پدر"),
        setOf("grandma", "granny", "nana", "grandmother", "مامان بزرگ", "مادربزرگ"),
        setOf("grandpa", "grandad", "granddad", "grandfather", "بابا بزرگ", "پدربزرگ"),
        setOf("wife", "hubby", "husband", "partner", "babe", "honey", "عزیزم", "همسر"),
        setOf("brother", "bro", "داداش", "برادر"),
        setOf("sister", "sis", "آبجی", "خواهر"),
    )

    sealed class Match {
        data class One(val contact: Contact) : Match()
        data class Several(val contacts: List<Contact>) : Match()
        data object None : Match()
    }

    /**
     * Who [query] means. An exact name or nickname wins outright; otherwise one clearly better match is picked,
     * and several equally good ones are returned so the model can ask which.
     */
    fun find(query: String, all: List<Contact>): Match {
        val q = simplify(query).removePrefix("my ").trim()
        if (q.isEmpty()) return Match.None
        val relation = RELATIONS.firstOrNull { q in it }
        fun score(c: Contact): Int {
            val names = listOf(simplify(c.name)) + c.nicknames.map { simplify(it) }
            val words = names.flatMap { it.split(' ') }
            return when {
                names.any { it == q } -> 100
                relation != null && names.any { it in relation } -> 95
                relation != null && words.any { it in relation } -> 85
                words.firstOrNull() == q -> 80                  // first name
                q.contains(' ') && names.any { it.startsWith(q) } -> 75
                // "dr patel", "sara a": every word the user said starts a word of the name
                q.contains(' ') && q.split(' ').all { w -> words.any { it.startsWith(w) } } -> 72
                words.any { it == q } -> 70                     // surname, or a middle name
                q.length >= 3 && words.any { it.startsWith(q) } -> 50
                q.length >= 3 && names.any { it.contains(q) } -> 30
                else -> 0
            }
        }
        val scored = all.map { it to score(it) }.filter { it.second > 0 }.sortedByDescending { it.second }
        if (scored.isEmpty()) return Match.None
        val best = scored.first().second
        val top = scored.takeWhile { it.second == best }.map { it.first }.distinctBy { it.id }
        return if (top.size == 1) Match.One(top.first()) else Match.Several(top.take(6))
    }

    /** The number to call or text: the default one, else a mobile, else the first. */
    fun bestPhone(c: Contact): Contact.Entry? =
        c.phones.firstOrNull { it.primary } ?: c.phones.firstOrNull { it.label.equals("mobile", true) } ?: c.phones.firstOrNull()

    fun bestEmail(c: Contact): Contact.Entry? = c.emails.firstOrNull { it.primary } ?: c.emails.firstOrNull()

    /** What the model reads for the found people. */
    fun describe(list: List<Contact>): JSONArray = JSONArray().apply {
        list.forEach { c ->
            put(JSONObject().put("name", c.name)
                .put("phones", JSONArray().apply { c.phones.forEach { put(entry(it)) } })
                .put("emails", JSONArray().apply { c.emails.forEach { put(entry(it)) } })
                .apply { if (c.nicknames.isNotEmpty()) put("nicknames", JSONArray(c.nicknames)) })
        }
    }

    private fun entry(e: Contact.Entry) = JSONObject().put("value", e.value).put("label", e.label).apply { if (e.primary) put("default", true) }

    private fun simplify(s: String) = s.lowercase().trim().replace(Regex("[^\\p{L}\\p{N} ]+"), " ").replace(Regex("\\s+"), " ").trim()
}
