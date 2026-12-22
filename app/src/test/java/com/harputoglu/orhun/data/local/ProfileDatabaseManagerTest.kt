package com.harputoglu.orhun.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileDatabaseManagerTest {

    @Test
    fun profileDatabaseNamesAreUniquePerProfile() {
        assertEquals("orhun_db_p1", DatabaseCipher.profileDbName(1))
        assertEquals("orhun_db_p42", DatabaseCipher.profileDbName(42))
        assertEquals(1L, DatabaseCipher.profileIdFromDbName("orhun_db_p1"))
        assertEquals(42L, DatabaseCipher.profileIdFromDbName("orhun_db_p42"))
        assertNull(DatabaseCipher.profileIdFromDbName("orhun_db"))
        assertNull(DatabaseCipher.profileIdFromDbName("orhun_db_legacy.bak"))
        assertNull(DatabaseCipher.profileIdFromDbName("orhun_db_p0"))
        assertNull(DatabaseCipher.profileIdFromDbName("orhun_db_px"))
    }

    @Test
    fun copyRulesIsolateProfileDataAndKeepRegistryAndGlobalTablesOnMain() {
        // Registre des profils et identité Room recopiés dans chaque base.
        assertEquals(ProfileDatabaseManager.CopyRule.ALL, ProfileDatabaseManager.copyRuleFor("profiles", false, 2, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.ALL, ProfileDatabaseManager.copyRuleFor("room_master_table", false, 2, 1))

        // Tables avec profileId : chaque profil ne reçoit que ses lignes.
        assertEquals(ProfileDatabaseManager.CopyRule.PROFILE, ProfileDatabaseManager.copyRuleFor("notes", true, 2, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.PROFILE_OR_ORPHAN_MAIN, ProfileDatabaseManager.copyRuleFor("notes", true, 1, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.PROFILE, ProfileDatabaseManager.copyRuleFor("documents", true, 3, 1))

        // Versions filtrées par les notes/documents du profil.
        assertEquals(ProfileDatabaseManager.CopyRule.NOTE_VERSIONS, ProfileDatabaseManager.copyRuleFor("note_versions", false, 2, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.DOC_VERSIONS, ProfileDatabaseManager.copyRuleFor("document_versions", false, 2, 1))

        // Tables globales sans profileId : uniquement dans le profil principal.
        assertEquals(ProfileDatabaseManager.CopyRule.ALL, ProfileDatabaseManager.copyRuleFor("contact_log", false, 1, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.NONE, ProfileDatabaseManager.copyRuleFor("contact_log", false, 2, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.NONE, ProfileDatabaseManager.copyRuleFor("action_log", false, 5, 1))
        assertEquals(ProfileDatabaseManager.CopyRule.ALL, ProfileDatabaseManager.copyRuleFor("action_log", false, 7, 7))
    }

    @Test
    fun registryJsonRoundTripsAllProfileFields() {
        val rows = listOf(
            ProfileDatabaseManager.ProfileRow(
                id = 1, name = "Moi", kind = "main", aiName = "Orhun", personality = "friend",
                language = "fr", theme = "dark", wakeWord = "orhun", createdAt = 1234L,
                pinHash = "abc", patternHash = "def", dailyLimitMinutes = 45, avatarId = "robot_1"
            ),
            ProfileDatabaseManager.ProfileRow(
                id = 7, name = "Enfant", kind = "child", aiName = "Bilge", personality = "teacher",
                language = "tr", theme = "system", wakeWord = "", createdAt = 5678L,
                pinHash = "", patternHash = "", dailyLimitMinutes = 30, avatarId = "mini_1"
            )
        )
        val json = ProfileDatabaseManager.registryToJson(rows)
        val back = ProfileDatabaseManager.registryFromJson(json)
        assertEquals(rows, back)
    }

    @Test
    fun registryRejectsCorruptJsonAndInvalidIds() {
        assertTrue(ProfileDatabaseManager.registryFromJson(null).isEmpty())
        assertTrue(ProfileDatabaseManager.registryFromJson("").isEmpty())
        assertTrue(ProfileDatabaseManager.registryFromJson("not json").isEmpty())
        assertTrue(ProfileDatabaseManager.registryFromJson("[{\"id\":0},{\"id\":-2}]").isEmpty())
        val one = ProfileDatabaseManager.registryFromJson("[{\"id\":3,\"name\":\"Test\"}]")
        assertEquals(1, one.size)
        assertEquals(3L, one[0].id)
        assertEquals("Test", one[0].name)
        assertEquals("Orhun", one[0].aiName)
        assertEquals("robot_default", one[0].avatarId)
    }

    @Test
    fun profileKeyPreferenceNamesAreDistinctPerProfile() {
        assertEquals("profile_key_1_iv", DatabaseKeyManager.profileIvKey(1))
        assertEquals("profile_key_1_ct", DatabaseKeyManager.profileCtKey(1))
        assertEquals("profile_key_2_iv", DatabaseKeyManager.profileIvKey(2))
        assertTrue(DatabaseKeyManager.profileIvKey(1) != DatabaseKeyManager.profileIvKey(2))
        assertEquals("profile_key_9_fallback", DatabaseKeyManager.profileFallbackKey(9))
        assertEquals("profile_key_9_regenerated", DatabaseKeyManager.profileRegeneratedKey(9))
    }
}
