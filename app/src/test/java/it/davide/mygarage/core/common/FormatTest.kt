package it.davide.mygarage.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FormatTest {
    @Test
    fun `km con il punto delle migliaia`() {
        assertThat(Format.km(950)).isEqualTo("950 km")
        assertThat(Format.km(8200)).isEqualTo("8.200 km")
        assertThat(Format.km(38200)).isEqualTo("38.200 km")
        assertThat(Format.km(1234567)).isEqualTo("1.234.567 km")
        assertThat(Format.integer(-1500)).isEqualTo("-1.500")
    }

    @Test
    fun `decimali con la virgola`() {
        assertThat(Format.decimal(18.456, 1)).isEqualTo("18,5")
        assertThat(Format.decimal(1234.5, 2)).isEqualTo("1.234,50")
        assertThat(Format.decimal(-0.5, 1)).isEqualTo("-0,5")
        assertThat(Format.quantity(12340)).isEqualTo("12,34")
        assertThat(Format.quantity(40000)).isEqualTo("40")
        assertThat(Format.unitPrice(1849)).isEqualTo("1,849 €")
    }

    @Test
    fun `lettura degli importi`() {
        assertThat(Parse.cents("45,50")).isEqualTo(4550)
        assertThat(Parse.cents("45.5")).isEqualTo(4550)
        assertThat(Parse.cents("1.234,50")).isEqualTo(123450)
        assertThat(Parse.cents("1.234")).isEqualTo(123400)
        assertThat(Parse.cents("120 €")).isEqualTo(12000)
        assertThat(Parse.cents("")).isNull()
        assertThat(Parse.cents("abc")).isNull()
        assertThat(Parse.cents("-5")).isNull()
        assertThat(Parse.milli("1,849")).isEqualTo(1849)
        assertThat(Parse.milli("1.849")).isEqualTo(1849)
        assertThat(Parse.km("38.200")).isEqualTo(38200)
        assertThat(Parse.km("")).isNull()
    }

    @Test
    fun `valori per i campi di input`() {
        assertThat(Parse.centsToInput(4550)).isEqualTo("45,50")
        assertThat(Parse.milliToInput(40000)).isEqualTo("40")
        assertThat(Parse.milliToInput(1849, 3)).isEqualTo("1,849")
        assertThat(Parse.milliToInput(1800, 3)).isEqualTo("1,800")
    }
}
