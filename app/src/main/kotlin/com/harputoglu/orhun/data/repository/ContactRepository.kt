package com.harputoglu.orhun.data.repository

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.ContactsContract
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.ContactCorrectionEntity
import com.harputoglu.orhun.data.local.entity.ContactLogEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.PhoneticMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

data class Contact(val id: String, val name: String, val phoneNumber: String?, val email: String? = null)

private data class SearchEntry(
    val contact: Contact,
    val sortName: String,
    val preparedName: PhoneticMatcher.Prepared,
    val phoneDigits: String?,
    val normalizedEmail: String?
)

private data class CachedContacts(
    val timestamp: Long,
    val contacts: List<Contact>,
    val entries: Deferred<List<SearchEntry>>
)

/**
 * Accès local aux contacts et recherche intelligente.
 * Les contacts ne quittent jamais l'appareil.
 */
class ContactRepository(private val context: Context) {

    private companion object {
        const val CACHE_TTL_MS = 30_000L
        val cacheLock = Any()
        val indexScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        @Volatile private var cache: CachedContacts? = null
        private var cacheGeneration = 0L
        private var observerRegistered = false

        fun invalidateCache() {
            synchronized(cacheLock) {
                cache = null
                cacheGeneration++
            }
        }

        fun ensureContactObserver(context: Context) {
            synchronized(cacheLock) {
                if (observerRegistered) return
                val appContext = context.applicationContext ?: context
                val resolver = appContext.contentResolver
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = invalidateCache()
                    override fun onChange(selfChange: Boolean, uri: Uri?) = invalidateCache()
                    override fun onChange(selfChange: Boolean, uri: Uri?, flags: Int) = invalidateCache()
                }
                var registered = false
                listOf(
                    ContactsContract.Contacts.CONTENT_URI,
                    ContactsContract.RawContacts.CONTENT_URI,
                    ContactsContract.Data.CONTENT_URI
                ).forEach { uri ->
                    if (runCatching { resolver.registerContentObserver(uri, true, observer) }.isSuccess) {
                        registered = true
                    }
                }
                if (registered) observerRegistered = true
            }
        }
    }

    init {
        ensureContactObserver(context)
    }

    suspend fun searchContacts(query: String, forceRefresh: Boolean = false): List<Contact> {
        val cached = getCachedContacts(forceRefresh)
        val contacts = cached.contacts
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return withContext(Dispatchers.Default) { contacts.sortedBy { it.name.lowercase() } }
        }

        // Correction apprise : la recherche correspond à un contact déjà choisi
        val correctionKey = PhoneticMatcher.correctionKey(trimmed)
        val correction = withContext(Dispatchers.IO) {
            runCatching { OrhunApp.database.contactCorrectionDao().findByQuery(correctionKey) }.getOrNull()
        }
        val correctedContact = correction?.let { c ->
            contacts.firstOrNull { it.id == c.contactId }
        }

        return withContext(Dispatchers.Default) {
            val queryDigits = trimmed.filter { it.isDigit() }
            val queryFlat = PhoneticMatcher.normalize(trimmed)
            val preparedQuery = PhoneticMatcher.prepare(trimmed)
            val entries = cached.entries.await()
            val matches = entries.mapNotNull { entry ->
                val nameScore = PhoneticMatcher.matchScorePrepared(preparedQuery, entry.preparedName)
                val phoneMatch = queryDigits.length >= 4 && entry.phoneDigits?.contains(queryDigits) == true
                val emailMatch = queryFlat.length >= 3 && entry.normalizedEmail?.contains(queryFlat) == true
                val score = when {
                    phoneMatch || emailMatch -> 0
                    else -> nameScore
                }
                score?.let { entry to it }
            }
                .sortedWith(compareBy({ it.second }, { it.first.sortName }))
                .map { it.first.contact }

            if (correctedContact != null) {
                listOf(correctedContact) + matches.filter { it.id != correctedContact.id }
            } else {
                matches
            }
        }
    }

    private suspend fun getCachedContacts(forceRefresh: Boolean): CachedContacts = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        if (!forceRefresh) {
            cache?.let { cached ->
                if (now - cached.timestamp < CACHE_TTL_MS) return@withContext cached
            }
        }
        while (true) {
            val generation = synchronized(cacheLock) { cacheGeneration }
            val loaded = loadContacts()
            val entries = indexScope.async { buildSearchEntries(loaded) }
            val fresh = CachedContacts(SystemClock.elapsedRealtime(), loaded, entries)
            val stored = synchronized(cacheLock) {
                if (generation == cacheGeneration) {
                    cache = fresh
                    true
                } else {
                    false
                }
            }
            if (stored) return@withContext fresh
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    suspend fun getAllContacts(forceRefresh: Boolean = false): List<Contact> =
        getCachedContacts(forceRefresh).contacts

    private fun buildSearchEntries(contacts: List<Contact>): List<SearchEntry> =
        contacts.map { contact ->
            SearchEntry(
                contact = contact,
                sortName = contact.name.lowercase(),
                preparedName = PhoneticMatcher.prepare(contact.name),
                phoneDigits = contact.phoneNumber?.filter { it.isDigit() },
                normalizedEmail = contact.email?.let { PhoneticMatcher.normalize(it) }
            )
        }

    private fun loadContacts(): List<Contact> {
        val resolver = context.contentResolver
        val contactsById = LinkedHashMap<String, Contact>()

        runCatching {
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID)
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIndex) ?: continue
                    val name = cursor.getString(nameIndex) ?: continue
                    if (name.isNotBlank()) contactsById[id] = Contact(id, name, null, null)
                }
            }
        }

        if (contactsById.isEmpty()) return emptyList()

        val phones = HashMap<String, String>()
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIndex) ?: continue
                    if (phones.containsKey(id)) continue
                    val number = cursor.getString(numberIndex)?.trim()
                    if (!number.isNullOrEmpty()) phones[id] = number
                }
            }
        }

        val emails = HashMap<String, String>()
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Email.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Email.ADDRESS
                ),
                null, null, null
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.CONTACT_ID)
                val addressIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Email.ADDRESS)
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIndex) ?: continue
                    if (emails.containsKey(id)) continue
                    val address = cursor.getString(addressIndex)?.trim()
                    if (!address.isNullOrEmpty()) emails[id] = address
                }
            }
        }

        return contactsById.map { (id, contact) ->
            contact.copy(phoneNumber = phones[id], email = emails[id])
        }.sortedBy { it.name.lowercase() }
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
