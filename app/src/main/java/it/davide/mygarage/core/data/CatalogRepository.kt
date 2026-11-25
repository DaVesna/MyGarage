package it.davide.mygarage.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import it.davide.mygarage.core.database.InterventionType
import it.davide.mygarage.core.database.InterventionTypeDao
import it.davide.mygarage.core.domain.catalog.CatalogEntry
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CatalogRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: InterventionTypeDao,
) {
    private val mutex = Mutex()
    private var seeded = false

    private val entries: Map<String, CatalogEntry> by lazy {
        context.assets.open("catalog/it.json").bufferedReader().use { it.readText() }
            .let(CatalogEntry::parseList)
            .associateBy { it.key }
    }

    /** Allinea la tabella al catalogo incluso nell'app: aggiunge le voci nuove e aggiorna quelle cambiate. */
    suspend fun ensureSeeded() = mutex.withLock {
        if (seeded) return@withLock
        withContext(Dispatchers.IO) {
            val existing = dao.all().filter { it.catalogKey != null }.associateBy { it.catalogKey }
            dao.insertAll(entries.values.filter { it.key !in existing }.map { it.toRow() })
            entries.values.forEach { e ->
                val row = existing[e.key] ?: return@forEach
                val updated = row.copy(
                    categoryCode = e.category,
                    vehicleTypes = e.vehicles,
                    componentKind = e.kind,
                    componentSlot = e.slot,
                )
                if (updated != row) dao.update(updated)
            }
        }
        seeded = true
    }

    private fun CatalogEntry.toRow() = InterventionType(
        catalogKey = key,
        categoryCode = category,
        vehicleTypes = vehicles,
        componentKind = kind,
        componentSlot = slot,
    )

    val types: Flow<List<InterventionInfo>> = flow {
        ensureSeeded()
        emitAll(dao.observeAll().map { rows -> rows.map(::toInfo) })
    }

    val typesById: Flow<Map<Long, InterventionInfo>> = types.map { list -> list.associateBy { it.id } }

    suspend fun get(id: Long): InterventionInfo? {
        ensureSeeded()
        return dao.get(id)?.let(::toInfo)
    }

    suspend fun byKey(key: String): InterventionInfo? {
        ensureSeeded()
        return dao.byKey(key)?.let(::toInfo)
    }

    fun toInfo(row: InterventionType): InterventionInfo {
        val entry = row.catalogKey?.let { entries[it] }
        return InterventionInfo(
            id = row.id,
            key = row.catalogKey,
            name = row.customName ?: entry?.name ?: row.catalogKey.orEmpty(),
            category = row.categoryCode,
            vehicleTypes = row.vehicleTypes,
            kind = row.componentKind,
            slot = row.componentSlot,
            synonyms = entry?.synonyms.orEmpty(),
            hidden = row.hidden,
            lastUsedAt = row.lastUsedAt,
            useCount = row.useCount,
        )
    }

    /** I tipi personalizzati valgono per tutti i mezzi. */
    suspend fun addCustom(name: String, category: Category): InterventionInfo {
        val row = InterventionType(customName = name.trim(), categoryCode = category, vehicleTypes = "AMSF")
        return toInfo(row.copy(id = dao.insert(row)))
    }

    suspend fun rename(id: Long, name: String, category: Category) {
        dao.get(id)?.takeIf { it.catalogKey == null }
            ?.let { dao.update(it.copy(customName = name.trim(), categoryCode = category)) }
    }

    suspend fun setHidden(id: Long, hidden: Boolean) {
        dao.get(id)?.let { dao.update(it.copy(hidden = hidden)) }
    }

    /** Elimina il tipo solo se non è mai stato usato. */
    suspend fun deleteIfUnused(id: Long): Boolean {
        if (dao.usages(id) > 0) return false
        dao.deleteCustom(id)
        return true
    }

    suspend fun refreshUsage() = dao.refreshUsage()
}
