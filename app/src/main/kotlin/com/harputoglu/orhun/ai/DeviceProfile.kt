package com.harputoglu.orhun.ai

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.harputoglu.orhun.util.StorageManager
import java.io.File
import java.util.Locale

enum class DeviceTier { LOW, MEDIUM, HIGH }

/**
 * Caractéristiques de l'appareil utilisées pour choisir les modèles d'IA.
 * Les valeurs sont en mégaoctets (1 Mo = 1 000 000 octets).
 */
data class DeviceProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val freeStorageMb: Long,
    val cores: Int,
    val abis: List<String>
) {
    val tier: DeviceTier
        get() = when {
            totalRamMb >= 7600 -> DeviceTier.HIGH
            totalRamMb >= 5500 -> DeviceTier.MEDIUM
            else -> DeviceTier.LOW
        }

    /** Vrai si l'appareil a un processeur pris en charge par les bibliothèques natives. */
    val supportsNativeLlm: Boolean
        get() = abis.any { it == "arm64-v8a" || it == "armeabi-v7a" || it == "x86_64" }

    /**
     * Taille maximale d'un modèle pour la RAM de l'appareil.
     * On garde 1,2 Go pour Android et l'application, et le modèle prend environ 1,35 fois sa taille en mémoire.
     */
    val ramModelLimitBytes: Long
        get() = ((totalRamMb - 1200).coerceAtLeast(0)) * 1_000_000L * 100 / 135

    /** Taille maximale d'un modèle pour le stockage libre, avec 300 Mo de marge. */
    val storageModelLimitBytes: Long
        get() = ((freeStorageMb - 300).coerceAtLeast(0)) * 1_000_000L

    val ramGbLabel: String get() = String.format(Locale.US, "%.1f", totalRamMb / 1000.0)
    val freeStorageGbLabel: String get() = String.format(Locale.US, "%.1f", freeStorageMb / 1000.0)
}

object DeviceProfiles {
    fun collect(context: Context): DeviceProfile {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(mi) }
        val totalMb = (mi.totalMem / 1_000_000L).takeIf { it > 0L } ?: fallbackTotalRamMb()
        val availMb = mi.availMem / 1_000_000L
        // Espace libre du dossier qui reçoit les modèles (interne ou carte SD).
        val freeMb = runCatching {
            StorageManager.freeSpaceFor(StorageManager.bigDir(context, "models").path) / 1_000_000L
        }.getOrDefault(0L)
        return DeviceProfile(
            totalRamMb = totalMb,
            availableRamMb = availMb,
            freeStorageMb = freeMb,
            cores = Runtime.getRuntime().availableProcessors(),
            abis = runCatching { Build.SUPPORTED_ABIS.toList() }.getOrDefault(emptyList())
        )
    }

    private fun fallbackTotalRamMb(): Long = runCatching {
        File("/proc/meminfo").readLines()
            .firstOrNull { it.startsWith("MemTotal:") }
            ?.trim()
            ?.split(Regex("\\s+"))
            ?.getOrNull(1)
            ?.toLongOrNull()
            ?.div(1000L)
            ?: 0L
    }.getOrDefault(0L)
}
