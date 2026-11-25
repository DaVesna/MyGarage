package it.davide.mygarage.core.backup

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CsvTest {
    @Test
    fun `formato per Excel italiano`() {
        val text = Csv.write(listOf(listOf("nome", "note"), listOf("Ténéré", "a;b")))
        assertThat(text).isEqualTo("\uFEFFnome;note\r\nTénéré;\"a;b\"\r\n")
        assertThat(text.toByteArray(Charsets.UTF_8).take(3)).containsExactly(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()).inOrder()
    }

    @Test
    fun `andata e ritorno con casi difficili`() {
        val rows = listOf(
            listOf("a", "b", "c"),
            listOf("virgola, punto; e \"virgolette\"", "riga 1\nriga 2\r\nriga 3", ""),
            listOf(" spazio iniziale", "àèìòù €", "\"tutto\""),
            listOf("=1+1", "'", "\t"),
        )
        assertThat(Csv.parse(Csv.write(rows)).map { it.fields }).isEqualTo(rows)
    }

    @Test
    fun `numeri di riga con campi su più righe`() {
        val records = Csv.parse("a;b\r\n\"x\ny\";1\r\nz;2\r\n\r\nw;3")
        assertThat(records.map { it.line }).containsExactly(1, 2, 4, 6).inOrder()
        assertThat(records.last().fields).containsExactly("w", "3").inOrder()
    }

    @Test
    fun `accetta LF e file senza BOM`() {
        assertThat(Csv.parse("a;b\n1;2\n").map { it.fields }).containsExactly(listOf("a", "b"), listOf("1", "2")).inOrder()
        assertThat(Csv.parse("")).isEmpty()
    }
}
