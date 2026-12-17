package app.olauncher.features.assistant

import app.olauncher.features.assistant.domain.Contact
import app.olauncher.features.assistant.domain.Contact.Entry
import app.olauncher.features.assistant.domain.Contacts
import app.olauncher.features.assistant.domain.Panel
import app.olauncher.features.assistant.domain.Panels
import app.olauncher.features.assistant.domain.Tools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsTest {
    private val book = listOf(
        Contact(1, "Sara Ahmadi", phones = listOf(Entry("020 7946 0000", "home"), Entry("+44 7700 900123", "mobile")), emails = listOf(Entry("sara@example.com"))),
        Contact(2, "Sara Jones", phones = listOf(Entry("+44 7700 900456", "mobile"))),
        Contact(3, "Mum", phones = listOf(Entry("+44 7700 900789", "mobile"))),
        Contact(4, "Reza Karimi", phones = listOf(Entry("0912 000 0000", "work", primary = true), Entry("0935 111 1111", "mobile")), nicknames = listOf("Baba")),
        Contact(5, "Dr. Anil Patel", emails = listOf(Entry("a.patel@clinic.example", "work"))),
    )

    private fun one(q: String) = (Contacts.find(q, book) as Contacts.Match.One).contact.id

    @Test fun findsThePersonMeant() {
        assertEquals(1, one("Sara Ahmadi"))
        assertEquals(1, one("sara a"))
        assertEquals(3, one("mom"))                 // a relation matches what the contact is saved as
        assertEquals(3, one("my mother"))
        assertEquals(4, one("dad"))                 // …or their nickname
        assertEquals(4, one("بابا"))
        assertEquals(5, one("patel"))               // surname
        assertEquals(5, one("Dr Patel"))
        assertEquals(4, one("reza"))
    }

    @Test fun asksWhenItCouldBeSeveralAndNeverGuessesStrangers() {
        val m = Contacts.find("Sara", book)
        assertTrue(m is Contacts.Match.Several)
        assertEquals(listOf(1L, 2L), (m as Contacts.Match.Several).contacts.map { it.id })
        assertEquals(Contacts.Match.None, Contacts.find("Tom", book))
        assertEquals(Contacts.Match.None, Contacts.find("", book))
        assertEquals(Contacts.Match.None, Contacts.find("sister", book))
    }

    @Test fun picksTheRightNumberAndAddress() {
        assertEquals("+44 7700 900123", Contacts.bestPhone(book[0])?.value)   // mobile over home
        assertEquals("0912 000 0000", Contacts.bestPhone(book[3])?.value)     // the user's default wins
        assertNull(Contacts.bestPhone(book[4]))
        assertEquals("a.patel@clinic.example", Contacts.bestEmail(book[4])?.value)
        val described = Contacts.describe(listOf(book[3])).getJSONObject(0)
        assertEquals("Reza Karimi", described.getString("name"))
        assertTrue(described.getJSONArray("phones").getJSONObject(0).getBoolean("default"))
    }

    @Test fun offeredAndAskedForWhenMissing() {
        assertTrue(Tools.ALL.any { it.name == Contacts.TOOL })
        val needs = """{"error":"No access to contacts.","needs":"contacts"}"""
        assertEquals(Panel.Access("contacts"), Panels.fromTool("call_number", needs))
        assertEquals(listOf(Panel.Access("contacts")), Panels.decode(Panels.encode(listOf(Panel.Access("contacts")))))
        assertNull(Panels.fromTool("call_number", """{"error":"No contact called \"Tom\""}"""))
    }
}
