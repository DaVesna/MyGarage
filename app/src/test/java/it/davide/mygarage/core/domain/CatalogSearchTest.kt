package it.davide.mygarage.core.domain

import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.core.domain.catalog.CatalogEntry
import it.davide.mygarage.core.domain.catalog.CatalogSearch
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.VehicleType
import org.junit.Test
import java.io.File
import java.time.Instant

class CatalogSearchTest {
    private val entries = CatalogEntry.parseList(File("src/main/assets/catalog/it.json").readText())
    private val types = entries.mapIndexed { i, e ->
        InterventionInfo(i + 1L, e.key, e.name, e.category, e.vehicles, e.kind, e.slot, e.synonyms)
    }

    private fun find(query: String, type: VehicleType, list: List<InterventionInfo> = types) =
        CatalogSearch.search(list, query, type).map { it.name }

    @Test
    fun `il catalogo ha tutte le voci con chiavi uniche`() {
        assertThat(entries).hasSize(175)
        assertThat(entries.map { it.key }.toSet()).hasSize(175)
        assertThat(entries.all { e -> e.vehicles.isNotEmpty() && e.vehicles.all { it in "AMSF" } }).isTrue()
        assertThat(entries.all { (it.kind == null) == (it.slot == null) }).isTrue()
    }

    @Test
    fun `pastiglie trova anteriori e posteriori`() {
        assertThat(find("pastiglie", VehicleType.MOTO).take(2))
            .containsExactly("Pastiglie freno anteriori", "Pastiglie freno posteriori")
    }

    @Test
    fun `gomme trova i pneumatici adatti al mezzo`() {
        assertThat(find("gomme", VehicleType.MOTO))
            .containsAtLeast("Sostituzione pneumatico anteriore", "Sostituzione pneumatico posteriore")
        assertThat(find("gomme", VehicleType.MOTO)).doesNotContain("Sostituzione treno pneumatici")
        assertThat(find("gomme", VehicleType.AUTO))
            .containsAtLeast("Sostituzione treno pneumatici", "Cambio gomme stagionale")
        assertThat(find("gomme", VehicleType.AUTO)).doesNotContain("Sostituzione pneumatico anteriore")
    }

    @Test
    fun `la catena di trasmissione non compare per un'auto`() {
        assertThat(find("catena", VehicleType.MOTO)).containsAtLeast("Kit trasmissione", "Sostituzione catena")
        // Restano le voci della distribuzione, che sull'auto esistono davvero.
        val auto = find("catena", VehicleType.AUTO)
        assertThat(auto.first()).isEqualTo("Catena distribuzione")
        assertThat(auto).containsNoneOf(
            "Kit trasmissione", "Sostituzione catena", "Lubrificazione catena", "Tensionamento catena", "Corona o pignone",
        )
    }

    @Test
    fun `cinghia trova distribuzione e servizi`() {
        assertThat(find("cinghia", VehicleType.AUTO)).containsAtLeast("Cinghia servizi", "Kit distribuzione")
    }

    @Test
    fun `maiuscole e accenti non contano`() {
        assertThat(find("ÒLIO", VehicleType.AUTO)).isEqualTo(find("olio", VehicleType.AUTO))
        assertThat(find("proprieta", VehicleType.AUTO)).contains("Passaggio di proprietà")
    }

    @Test
    fun `prima inizio nome poi parola poi sinonimo`() {
        val r = find("filtro", VehicleType.AUTO)
        assertThat(r.first()).startsWith("Filtro")
        assertThat(r.indexOf("Filtro olio")).isLessThan(r.indexOf("Filtri GPL"))
        val batteria = find("batteria", VehicleType.AUTO)
        assertThat(batteria).containsExactly("Ricarica batteria", "Sostituzione batteria").inOrder()
    }

    @Test
    fun `a parità di pertinenza vince l'uso recente`() {
        val used = types.map {
            if (it.name == "Sostituzione batteria") it.copy(lastUsedAt = Instant.ofEpochSecond(100)) else it
        }
        assertThat(find("batteria", VehicleType.AUTO, used).first()).isEqualTo("Sostituzione batteria")
    }

    @Test
    fun `i tipi nascosti non compaiono e senza testo si vedono i recenti`() {
        val list = types.map {
            when (it.name) {
                "Tagliando" -> it.copy(lastUsedAt = Instant.ofEpochSecond(10))
                "Lavaggio" -> it.copy(lastUsedAt = Instant.ofEpochSecond(20))
                "Equilibratura" -> it.copy(hidden = true)
                else -> it
            }
        }
        assertThat(find("", VehicleType.AUTO, list)).containsExactly("Lavaggio", "Tagliando").inOrder()
        assertThat(find("equilibratura", VehicleType.AUTO, list)).isEmpty()
    }
}
