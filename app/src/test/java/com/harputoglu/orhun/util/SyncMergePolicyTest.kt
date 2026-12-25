package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergePolicyTest {

    @Test
    fun newerTimestampWinsInBothOrders() {
        val olderFp = SyncMergePolicy.fingerprint("note", "ancienne version")
        val newerFp = SyncMergePolicy.fingerprint("note", "nouvelle version")
        assertTrue(
            SyncMergePolicy.resolve(
                localUpdatedAt = 100L, localDeleted = false, localFingerprint = olderFp,
                incomingUpdatedAt = 200L, incomingDeleted = false, incomingFingerprint = newerFp
            )
        )
        assertFalse(
            SyncMergePolicy.resolve(
                localUpdatedAt = 200L, localDeleted = false, localFingerprint = newerFp,
                incomingUpdatedAt = 100L, incomingDeleted = false, incomingFingerprint = olderFp
            )
        )
    }

    @Test
    fun identicalVersionIsNotAppliedAgain() {
        val fp = SyncMergePolicy.fingerprint("note", "même contenu")
        assertFalse(
            SyncMergePolicy.resolve(
                localUpdatedAt = 100L, localDeleted = false, localFingerprint = fp,
                incomingUpdatedAt = 100L, incomingDeleted = false, incomingFingerprint = fp
            )
        )
    }

    @Test
    fun equalTimestampConflictHasOneDeterministicWinner() {
        val fpA = SyncMergePolicy.fingerprint("note", "version A")
        val fpB = SyncMergePolicy.fingerprint("note", "version B")

        val aBeatsB = SyncMergePolicy.resolve(
            localUpdatedAt = 100L, localDeleted = false, localFingerprint = fpA,
            incomingUpdatedAt = 100L, incomingDeleted = false, incomingFingerprint = fpB
        )
        val bBeatsA = SyncMergePolicy.resolve(
            localUpdatedAt = 100L, localDeleted = false, localFingerprint = fpB,
            incomingUpdatedAt = 100L, incomingDeleted = false, incomingFingerprint = fpA
        )
        // Un seul gagnant, et le choix est le même quel que soit le côté qui fusionne.
        assertNotEquals(aBeatsB, bBeatsA)
    }

    @Test
    fun deletionWinsTieAgainstActiveVersion() {
        val activeFp = SyncMergePolicy.fingerprint("note", "contenu actif")
        val deletedFp = SyncMergePolicy.fingerprint("note", "contenu supprimé")
        assertTrue(
            SyncMergePolicy.resolve(
                localUpdatedAt = 100L, localDeleted = false, localFingerprint = activeFp,
                incomingUpdatedAt = 100L, incomingDeleted = true, incomingFingerprint = deletedFp
            )
        )
        assertFalse(
            SyncMergePolicy.resolve(
                localUpdatedAt = 100L, localDeleted = true, localFingerprint = deletedFp,
                incomingUpdatedAt = 100L, incomingDeleted = false, incomingFingerprint = activeFp
            )
        )
    }

    @Test
    fun newerActiveVersionCanWinOverOlderDeletion() {
        val deletedFp = SyncMergePolicy.fingerprint("note", "supprimée")
        val activeFp = SyncMergePolicy.fingerprint("note", "re-créée")
        assertTrue(
            SyncMergePolicy.resolve(
                localUpdatedAt = 100L, localDeleted = true, localFingerprint = deletedFp,
                incomingUpdatedAt = 200L, incomingDeleted = false, incomingFingerprint = activeFp
            )
        )
    }

    @Test
    fun fingerprintIsStableAndCoversAllFields() {
        val a = SyncMergePolicy.fingerprint("phrase", "action", "general", true)
        val b = SyncMergePolicy.fingerprint("phrase", "action", "general", true)
        assertEquals(a, b)
        assertNotEquals(a, SyncMergePolicy.fingerprint("phrase", "action", "general", false))
        assertNotEquals(a, SyncMergePolicy.fingerprint("phrase", "autre action", "general", true))
        // Le préfixe de longueur évite les collisions de concaténation.
        assertNotEquals(
            SyncMergePolicy.fingerprint("a", "bc"),
            SyncMergePolicy.fingerprint("ab", "c")
        )
    }
}
