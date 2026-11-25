package it.davide.mygarage.feature

import com.google.common.truth.Truth.assertThat
import it.davide.mygarage.feature.refuel.RefuelField
import it.davide.mygarage.feature.refuel.RefuelFields
import it.davide.mygarage.feature.refuel.RefuelFormState
import org.junit.Test

class RefuelFieldsTest {
    private fun RefuelFormState.write(field: RefuelField, text: String): RefuelFormState {
        val s = when (field) {
            RefuelField.QUANTITY -> copy(quantity = text)
            RefuelField.PRICE -> copy(price = text)
            RefuelField.TOTAL -> copy(total = text)
        }
        return RefuelFields.recompute(s.copy(order = RefuelFields.touch(order, field, text.isBlank())))
    }

    @Test
    fun `quantità e prezzo danno il totale`() {
        val s = RefuelFormState().write(RefuelField.QUANTITY, "12,34").write(RefuelField.PRICE, "1,849")
        assertThat(s.total).isEqualTo("22,82")
        assertThat(s.computed).isEqualTo(RefuelField.TOTAL)
    }

    @Test
    fun `totale e prezzo danno la quantità`() {
        val s = RefuelFormState().write(RefuelField.TOTAL, "20").write(RefuelField.PRICE, "1,800")
        assertThat(s.quantity).isEqualTo("11,111")
    }

    @Test
    fun `totale e quantità danno il prezzo`() {
        val s = RefuelFormState().write(RefuelField.TOTAL, "22,82").write(RefuelField.QUANTITY, "12,34")
        assertThat(s.price).isEqualTo("1,849")
    }

    @Test
    fun `scrivendo il terzo si ricalcola il più vecchio`() {
        val s = RefuelFormState().write(RefuelField.QUANTITY, "10").write(RefuelField.PRICE, "2")
            .write(RefuelField.TOTAL, "30")
        assertThat(s.quantity).isEqualTo("15")
    }

    @Test
    fun `con un valore solo non si calcola nulla`() {
        val s = RefuelFormState().write(RefuelField.QUANTITY, "10")
        assertThat(s.computed).isNull()
        assertThat(s.total).isEmpty()
        // Svuotare un campo lo toglie dal calcolo.
        assertThat(s.write(RefuelField.PRICE, "2").write(RefuelField.PRICE, "").computed).isNull()
    }
}
