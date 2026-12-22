package com.harputoglu.orhun.data.repository

import android.content.Context
import android.provider.ContactsContract
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.ContactCorrectionEntity
import com.harputoglu.orhun.data.local.entity.ContactLogEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.PhoneticMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Contact(val id: String, val name: String, val phoneNumber: String?, val email: String? = null)

/**
 * Accès local aux contacts et recherche intelligente.
 * Les contacts ne quittent jamais l'appareil.
 */
class ContactRepository(private val context: Context) {

    suspend fun searchContacts(query: String): List<Contact> {
        val contacts = getAllContacts()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return contacts.sortedBy { it.name.lowercase() }
        }

        // Correction apprise : la recherche correspond à un contact déjà choisi
        val correctionKey = PhoneticMatcher.correctionKey(trimmed)
        val correction = withContext(Dispatchers.IO) {
            OrhunApp.database.contactCorrectionDao().findByQuery(correctionKey)
        }
        val correctedContact = correction?.let { c ->
            contacts.firstOrNull { it.id == c.contactId }
        }

        val queryDigits = trimmed.filter { it.isDigit() }
        val queryFlat = PhoneticMatcher.normalize(trimmed)
        val matches = contacts.mapNotNull { contact ->
            val nameScore = PhoneticMatcher.matchScore(trimmed, contact.name)
            val phoneMatch = queryDigits.length >= 4 && contact.phoneNumber
                ?.filter { it.isDigit() }
                ?.contains(queryDigits) == true
            val emailMatch = queryFlat.length >= 3 && contact.email
                ?.let { PhoneticMatcher.normalize(it).contains(queryFlat) } == true
            val score = when {
                phoneMatch || emailMatch -> 0
                else -> nameScore
            }
            score?.let { contact to it }
        }
            .sortedWith(compareBy({ it.second }, { it.first.name.lowercase() }))
            .map { it.first }

        return if (correctedContact != null) {
            listOf(correctedContact) + matches.filter { it.id != correctedContact.id }
        } else {
            matches
        }
    }

    suspend fun getAllContacts(): List<Contact> = withContext(Dispatchers.IO) {
        val contactList = mutableListOf<Contact>()
        val contentResolver = context.contentResolver
        val cursor = contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            null, null, null,
            "${ContactsContract.Contacts.DISPLAY_NAME} COLLATE NOCASE ASC"
        )

        cursor?.use {
            if (it.count > 0) {
                while (it.moveToNext()) {
                    val id = it.getString(it.getColumnIndex(ContactsContract.Contacts._ID)) ?: continue
                    val name = it.getString(it.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)) ?: continue

                    var phoneNumber: String? = null
                    if (it.getInt(it.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)) > 0) {
                        val phoneCursor = contentResolver.query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            null,
                            ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
                            arrayOf(id), null
                        )
                        phoneCursor?.use { pc ->
                            if (pc.moveToFirst()) {
                                phoneNumber = pc.getString(
                                    pc.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                                )
                            }
                        }
                    }
                    var email: String? = null
                    runCatching {
                        val emailCursor = contentResolver.query(
                            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
                            ContactsContract.CommonDataKinds.Email.CONTACT_ID + " = ?",
                            arrayOf(id), null
                        )
                        emailCursor?.use { ec ->
                            if (ec.moveToFirst()) {
                                email = ec.getString(0)
                            }
                        }
                    }
                    contactList.add(Contact(id, name, phoneNumber, email))
                }
            }
        }
        contactList
    }

    suspend fun learnCorrection(query: String, contact: Contact) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        val key = PhoneticMatcher.correctionKey(query)
        if (key.isEmpty()) return
        withContext(Dispatchers.IO) {
            OrhunApp.database.contactCorrectionDao().upsert(
                ContactCorrectionEntity(
                    queryKey = key,
                    contactId = contact.id,
                    contactName = contact.name
                )
            )
        }
    }

    suspend fun clearCorrections() {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        withContext(Dispatchers.IO) {
            OrhunApp.database.contactCorrectionDao().clearCorrections()
        }
    }

    suspend fun deleteCorrection(correction: ContactCorrectionEntity) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        withContext(Dispatchers.IO) {
            OrhunApp.database.contactCorrectionDao().delete(correction)
        }
    }

    suspend fun logContactAction(contactName: String, action: String) {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        withContext(Dispatchers.IO) {
            OrhunApp.database.contactLogDao().insertLog(
                ContactLogEntity(contactName = contactName, action = action)
            )
        }
    }

    suspend fun clearLogs() {
        if (IncognitoWriteGate.blocks(context, UserPreferences(context))) return
        withContext(Dispatchers.IO) {
            OrhunApp.database.contactLogDao().clearLogs()
        }
    }
}
