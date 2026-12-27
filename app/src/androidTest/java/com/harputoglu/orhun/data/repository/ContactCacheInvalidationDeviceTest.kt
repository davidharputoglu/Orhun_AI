package com.harputoglu.orhun.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.SystemClock
import android.provider.ContactsContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ContactCacheInvalidationDeviceTest {

    private lateinit var context: Context
    private lateinit var instrumentation: android.app.Instrumentation
    private val rawContactIds = mutableListOf<Long>()
    private val token = System.nanoTime().toString().takeLast(6).padStart(6, '0')
    private val phone = "555$token"

    @Before
    fun setUp() {
        instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        instrumentation.uiAutomation.adoptShellPermissionIdentity(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS
        )
    }

    @After
    fun tearDown() {
        runCatching { cleanupContacts() }
        runCatching { instrumentation.uiAutomation.dropShellPermissionIdentity() }
    }

    @Test
    fun modificationInvalidatesCache() = runBlocking {
        val repo = ContactRepository(context)
        val initialName = "OrhunCache Alpha $token"
        val updatedName = "OrhunCache Beta $token"

        val rawId = insertContact(initialName, phone)
        val initial = repo.searchContacts(phone, forceRefresh = true)
        assertEquals(initialName, initial.firstOrNull()?.name)

        renameContact(rawId, updatedName)

        val refreshed = awaitSearch(repo, phone) { list ->
            list.firstOrNull()?.name == updatedName
        }
        assertEquals(updatedName, refreshed.firstOrNull()?.name)
    }

    @Test
    fun importInvalidatesCache() = runBlocking {
        val repo = ContactRepository(context)
        repo.searchContacts("", forceRefresh = true)

        val importedName = "OrhunCache Import $token"
        insertContact(importedName, phone)

        val refreshed = awaitSearch(repo, "") { list ->
            list.any { it.name == importedName }
        }
        assertTrue(refreshed.any { it.name == importedName })
    }

    private fun insertContact(name: String, phoneNumber: String): Long {
        val resolver = context.contentResolver
        val rawValues = ContentValues().apply {
            put(ContactsContract.RawContacts.ACCOUNT_NAME, null as String?)
            put(ContactsContract.RawContacts.ACCOUNT_TYPE, null as String?)
        }
        val rawUri = resolver.insert(ContactsContract.RawContacts.CONTENT_URI, rawValues)
            ?: error("Impossible de créer le contact brut")
        val rawId = ContentUris.parseId(rawUri)
        rawContactIds += rawId

        val nameValues = ContentValues().apply {
            put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
            put(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
            )
            put(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
            put(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, name)
        }
        checkNotNull(resolver.insert(ContactsContract.Data.CONTENT_URI, nameValues))

        val phoneValues = ContentValues().apply {
            put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
            put(
                ContactsContract.Data.MIMETYPE,
                ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
            )
            put(ContactsContract.CommonDataKinds.Phone.NUMBER, phoneNumber)
            put(
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
            )
        }
        checkNotNull(resolver.insert(ContactsContract.Data.CONTENT_URI, phoneValues))
        instrumentation.waitForIdleSync()
        return rawId
    }

    private fun renameContact(rawId: Long, newName: String) {
        val values = ContentValues().apply {
            put(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, newName)
            put(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, newName)
        }
        val updated = context.contentResolver.update(
            ContactsContract.Data.CONTENT_URI,
            values,
            "${ContactsContract.Data.RAW_CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(
                rawId.toString(),
                ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
            )
        )
        assertTrue("Le nom du contact n'a pas été modifié", updated > 0)
    }

    private fun awaitSearch(
        repo: ContactRepository,
        query: String,
        timeoutMs: Long = 3_000L,
        predicate: (List<Contact>) -> Boolean
    ): List<Contact> = runBlocking {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        var last = emptyList<Contact>()
        while (SystemClock.elapsedRealtime() < deadline) {
            instrumentation.waitForIdleSync()
            last = repo.searchContacts(query)
            if (predicate(last)) return@runBlocking last
            delay(100)
        }
        last
    }

    private fun cleanupContacts() {
        if (rawContactIds.isEmpty()) return
        val resolver = context.contentResolver
        rawContactIds.forEach { rawId ->
            runCatching {
                resolver.delete(
                    ContactsContract.RawContacts.CONTENT_URI,
                    "${ContactsContract.RawContacts._ID} = ?",
                    arrayOf(rawId.toString())
                )
            }
        }
        rawContactIds.clear()
        instrumentation.waitForIdleSync()
    }
}
