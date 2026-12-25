package com.harputoglu.orhun.cast

/** Résultat d'une requête HTTP Range pour un média local. */
sealed interface CastRange {
    data object Full : CastRange
    data class Partial(val start: Long, val endInclusive: Long) : CastRange
    data object Unsatisfiable : CastRange
}

/** Analyse HTTP Range pour le mini-serveur local qui alimente Chromecast. */
object CastHttp {

    /**
     * Interprète un en-tête `Range: bytes=...`.
     * Retourne [CastRange.Full] si aucun en-tête ou plusieurs plages (non gérées),
     * [CastRange.Partial] pour une plage valide, [CastRange.Unsatisfiable] sinon.
     */
    fun parseRange(header: String?, totalLength: Long): CastRange {
        val raw = header?.trim().orEmpty()
        if (raw.isEmpty()) return CastRange.Full
        val match = Regex("^bytes=(\\d*)-(\\d*)$", RegexOption.IGNORE_CASE).matchEntire(raw)
            ?: return CastRange.Full
        if (totalLength < 0L) return CastRange.Full
        val first = match.groupValues[1]
        val last = match.groupValues[2]
        if (first.isEmpty() && last.isEmpty()) return CastRange.Unsatisfiable

        if (first.isEmpty()) {
            // Suffixe : bytes=-N = les N derniers octets.
            val suffix = last.toLongOrNull() ?: return CastRange.Unsatisfiable
            if (suffix <= 0L || totalLength == 0L) return CastRange.Unsatisfiable
            val start = (totalLength - suffix).coerceAtLeast(0L)
            return CastRange.Partial(start, totalLength - 1L)
        }

        val start = first.toLongOrNull() ?: return CastRange.Unsatisfiable
        if (start < 0L || totalLength == 0L || start >= totalLength) return CastRange.Unsatisfiable
        val requestedEnd = if (last.isEmpty()) totalLength - 1L else {
            last.toLongOrNull() ?: return CastRange.Unsatisfiable
        }
        if (requestedEnd < start) return CastRange.Unsatisfiable
        val end = requestedEnd.coerceAtMost(totalLength - 1L)
        return CastRange.Partial(start, end)
    }

    /** En-tête Content-Range pour une plage partielle. */
    fun contentRange(start: Long, endInclusive: Long, totalLength: Long): String =
        "bytes $start-$endInclusive/$totalLength"
}
