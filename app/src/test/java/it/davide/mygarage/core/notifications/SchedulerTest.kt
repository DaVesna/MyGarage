package it.davide.mygarage.core.notifications

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class SchedulerTest {
    private val nine = LocalTime.of(9, 0)

    private fun next(now: String) = DailyScheduler.nextRun(LocalDateTime.parse(now), nine).toString()

    @Test
    fun `prima dell'orario è oggi, dopo è domani`() {
        assertThat(next("2026-11-25T08:59:59")).isEqualTo("2026-11-25T09:00")
        // All'ora esatta l'allarme è appena scattato: il prossimo è domani.
        assertThat(next("2026-11-25T09:00:00")).isEqualTo("2026-11-26T09:00")
        assertThat(next("2026-12-31T22:00:00")).isEqualTo("2027-01-01T09:00")
    }
}
