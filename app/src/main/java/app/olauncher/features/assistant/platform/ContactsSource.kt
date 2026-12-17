package app.olauncher.features.assistant.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Data
import androidx.core.content.ContextCompat
import app.olauncher.features.assistant.domain.Contact

/**
 * Reads names, nicknames, numbers and email addresses from the phone's contacts, only when the user has
 * allowed it and only while a lookup runs. Nothing is cached or stored.
 */
object ContactsSource {

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Everyone with at least a number or an email address (call off the main thread). */
    fun all(context: Context): List<Contact> {
        if (!hasPermission(context)) return emptyList()
        data class Acc(val name: String, val phones: MutableList<Contact.Entry> = ArrayList(),
                       val emails: MutableList<Contact.Entry> = ArrayList(), val nicknames: MutableList<String> = ArrayList())
        val byId = LinkedHashMap<Long, Acc>()
        val projection = arrayOf(Data.CONTACT_ID, Data.DISPLAY_NAME_PRIMARY, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.IS_SUPER_PRIMARY)
        val selection = "${Data.MIMETYPE} IN (?, ?, ?)"
        val args = arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE)
        runCatching {
            context.contentResolver.query(Data.CONTENT_URI, projection, selection, args, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val name = c.getString(1)?.takeIf { it.isNotBlank() }
                    val value = c.getString(3)?.trim()?.takeIf { it.isNotEmpty() }
                    if (name != null && value != null) {
                    val acc = byId.getOrPut(id) { Acc(name) }
                    val type = c.getInt(4)
                    val custom = c.getString(5)
                    val primary = c.getInt(6) != 0
                    when (c.getString(2)) {
                        Phone.CONTENT_ITEM_TYPE -> if (acc.phones.none { same(it.value, value) })
                            acc.phones += Contact.Entry(value, phoneLabel(type, custom), primary)
                        Email.CONTENT_ITEM_TYPE -> if (acc.emails.none { it.value.equals(value, true) })
                            acc.emails += Contact.Entry(value, emailLabel(type, custom), primary)
                        Nickname.CONTENT_ITEM_TYPE -> acc.nicknames += value
                    }
                    }
                }
            }
        }
        return byId.mapNotNull { (id, a) ->
            if (a.phones.isEmpty() && a.emails.isEmpty()) null else Contact(id, a.name, a.phones, a.emails, a.nicknames)
        }
    }

    private fun same(a: String, b: String) = a.filter { it.isDigit() || it == '+' } == b.filter { it.isDigit() || it == '+' }

    private fun phoneLabel(type: Int, custom: String?) = when (type) {
        Phone.TYPE_MOBILE, Phone.TYPE_WORK_MOBILE -> "mobile"
        Phone.TYPE_HOME -> "home"
        Phone.TYPE_WORK, Phone.TYPE_COMPANY_MAIN -> "work"
        Phone.TYPE_MAIN -> "main"
        Phone.TYPE_CUSTOM -> custom.orEmpty()
        else -> "other"
    }

    private fun emailLabel(type: Int, custom: String?) = when (type) {
        Email.TYPE_HOME -> "home"
        Email.TYPE_WORK -> "work"
        Email.TYPE_CUSTOM -> custom.orEmpty()
        else -> "other"
    }
}
