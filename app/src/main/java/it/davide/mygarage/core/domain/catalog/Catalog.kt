package it.davide.mygarage.core.domain.catalog

import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.model.ComponentKind
import it.davide.mygarage.core.model.ComponentSlot
import it.davide.mygarage.core.model.VehicleType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import java.time.Instant

/** Riga di assets/catalog/it.json. */
@Serializable
data class CatalogEntry(
    val key: String,
    val name: String,
    val category: Category,
    val vehicles: String,
    val kind: ComponentKind? = null,
    val slot: ComponentSlot? = null,
    val synonyms: List<String> = emptyList(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parseList(text: String): List<CatalogEntry> = json.decodeFromString(text)
    }
}

/** Tipo di intervento pronto per l'interfaccia: riga del database più nome e sinonimi. */
data class InterventionInfo(
    val id: Long,
    val key: String?,
    val name: String,
    val category: Category,
    val vehicleTypes: String,
    val kind: ComponentKind? = null,
    val slot: ComponentSlot? = null,
    val synonyms: List<String> = emptyList(),
    val hidden: Boolean = false,
    val lastUsedAt: Instant? = null,
    val useCount: Int = 0,
) {
    val isCustom: Boolean get() = key == null
    val isSeasonalChange: Boolean get() = slot == ComponentSlot.CAMBIO_STAGIONALE

    fun fits(type: VehicleType): Boolean = type.letter in vehicleTypes
}

object CatalogKeys {
    const val SERVICE = "general_service"
    const val INSPECTION = "mot_inspection"
    const val INSURANCE = "insurance_renewal"
    const val ROAD_TAX = "road_tax"
}

object CatalogSearch {
    private val accents = Regex("\\p{Mn}+")
    private val separators = Regex("[^a-z0-9]+")

    /** Minuscole, senza accenti e con la punteggiatura ridotta a spazi. */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(accents, "")
            .replace(separators, " ")
            .trim()

    /**
     * Risultati per pertinenza: inizio del nome, poi parola nel nome, poi sinonimo.
     * A parità vince l'uso più recente, infine l'ordine alfabetico.
     */
    fun search(types: List<InterventionInfo>, query: String, vehicleType: VehicleType): List<InterventionInfo> {
        val q = normalize(query)
        val available = types.filter { !it.hidden && it.fits(vehicleType) }
        if (q.isEmpty()) return recent(available)
        return available
            .mapNotNull { type -> rank(type, q)?.let { type to it } }
            .sortedWith(
                compareBy<Pair<InterventionInfo, Int>> { it.second }
                    .thenByDescending { it.first.lastUsedAt ?: Instant.MIN }
                    .thenBy { normalize(it.first.name) },
            )
            .map { it.first }
    }

    fun recent(types: List<InterventionInfo>, limit: Int = 8): List<InterventionInfo> =
        types.filter { it.lastUsedAt != null }.sortedByDescending { it.lastUsedAt }.take(limit)

    private fun rank(type: InterventionInfo, q: String): Int? {
        val name = normalize(type.name)
        if (name.startsWith(q)) return 0
        val tokens = q.split(' ')
        val nameWords = name.split(' ')
        if (tokens.all { t -> nameWords.any { it.startsWith(t) } }) return 1
        val synonymWords = type.synonyms.flatMap { normalize(it).split(' ') }
        if (tokens.all { t -> synonymWords.any { it.startsWith(t) } || nameWords.any { it.startsWith(t) } }) return 2
        // Ultima spiaggia: il testo compare in mezzo a una parola ("bilanciatura" con "lanciat").
        if (q.length >= 3 && (q in name || type.synonyms.any { q in normalize(it) })) return 3
        return null
    }
}
