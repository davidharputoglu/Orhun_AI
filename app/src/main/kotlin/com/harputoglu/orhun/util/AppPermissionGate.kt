package com.harputoglu.orhun.util

import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.data.local.entity.AppPermissionEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences

/**
 * Permissions par application tierce : l'IA doit demander l'autorisation avant de
 * contrôler une application. Décisions : allow, deny, once, ask.
 * Les applications bancaires sont bloquées par défaut.
 * Les décisions sont propres à chaque profil utilisateur.
 */
object AppPermissionGate {

    private val bankingKeywords = listOf(
        "bank", "banque", "banking", "banco", "banca", "paypal", "revolut", "lydia", "n26",
        "credit", "crédit", "agricole", "boursorama", "fortuneo", "hello bank", "bourso",
        "yapı kredi", "yapi kredi", "ziraat", "iş bankası", "is bankasi", "garanti", "akbank",
        "halkbank", "vakıf", "vakif", "denizbank", "qnb", "enpara", "papara", "tosla"
    )

    private fun dao() = OrhunApp.database.appPermissionDao()

    /** Identifiant du profil actif (les permissions sont isolées par profil). */
    private fun profileId(): Long = runCatching {
        UserPreferences(OrhunApp.appContext).activeProfileId
    }.getOrDefault(1L)

    /** En incognito, aucune décision de permission n'est mémorisée. */
    private fun incognito(): Boolean = runCatching {
        UserPreferences(OrhunApp.appContext).incognito
    }.getOrDefault(false)

    suspend fun getDecision(pkg: String): String =
        runCatching { dao().get(profileId(), pkg)?.decision }.getOrNull() ?: UserPreferences.PERMISSION_ASK

    suspend fun setDecision(pkg: String, label: String, decision: String) {
        if (incognito()) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return
        }
        val safe = decision.takeIf {
            it == UserPreferences.PERMISSION_ALLOW || it == UserPreferences.PERMISSION_DENY ||
                it == UserPreferences.PERMISSION_ONCE || it == UserPreferences.PERMISSION_ASK
        } ?: UserPreferences.PERMISSION_ASK
        runCatching {
            dao().upsert(
                AppPermissionEntity(
                    profileId = profileId(),
                    packageName = pkg,
                    label = label.trim().take(80),
                    decision = safe,
                    decidedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun revoke(pkg: String) {
        if (incognito()) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return
        }
        runCatching { dao().delete(profileId(), pkg) }
    }

    suspend fun revokeAll() {
        if (incognito()) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return
        }
        runCatching { dao().clear(profileId()) }
    }

    suspend fun list(): List<AppPermissionEntity> =
        runCatching { dao().getAll(profileId()) }.getOrDefault(emptyList())

    /** Vrai si l'application ressemble à une application bancaire (bloquée par défaut). */
    fun isBankingApp(pkg: String, label: String): Boolean {
        val haystack = "${pkg.lowercase()} ${label.lowercase()}"
        return bankingKeywords.any { haystack.contains(it) }
    }

    /** Autorisation « une seule fois » : la décision redevient « à demander » après usage. */
    suspend fun consumeOnce(pkg: String) {
        if (incognito()) {
            IncognitoWriteGate.notifyBlocked(OrhunApp.appContext)
            return
        }
        val pid = profileId()
        val current = runCatching { dao().get(pid, pkg) }.getOrNull() ?: return
        if (current.decision == UserPreferences.PERMISSION_ONCE) {
            runCatching {
                dao().upsert(current.copy(decision = UserPreferences.PERMISSION_ASK, decidedAt = System.currentTimeMillis()))
            }
        }
    }
}
