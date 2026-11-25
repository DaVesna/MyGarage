package it.davide.mygarage.dev

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.ChartLegend
import it.davide.mygarage.core.designsystem.ChartSeries
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.EmptyState
import it.davide.mygarage.core.designsystem.FormAction
import it.davide.mygarage.core.designsystem.HorizontalBarRow
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.ListRow
import it.davide.mygarage.core.designsystem.MyGarageTheme
import it.davide.mygarage.core.designsystem.Notice
import it.davide.mygarage.core.designsystem.Odometer
import it.davide.mygarage.core.designsystem.PrimaryButton
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.SwitchRow
import it.davide.mygarage.core.model.AppStyle
import it.davide.mygarage.core.model.ThemeMode
import java.time.LocalDate

// Anteprime dei componenti del design system, nelle quattro combinazioni di stile e tema.

@Composable
private fun Gallery(style: AppStyle, theme: ThemeMode) = MyGarageTheme(style, theme) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Odometer(38200)
            SectionTitle("Titolo di sezione")
            ListRow("Riga", supporting = "Testo di supporto", icon = R.drawable.ic_build)
            SwitchRow("Interruttore", true, {})
            Notice("Avviso discreto")
            AppTextField("Ténéré", {}, "Nome")
            KmField("38200", {}, error = "Errore di esempio")
            DateField(LocalDate.of(2026, 10, 12), {}, "Data")
            ChoiceChips(listOf("Uno", "Due", "Tre"), "Due", { it }, {})
            FormAction("Azione secondaria", R.drawable.ic_add, {})
            HorizontalBarRow("Freni", "54,00 €", 0.6f, MaterialTheme.colorScheme.primary)
            ChartLegend(
                listOf(
                    ChartSeries("Manutenzione", MaterialTheme.colorScheme.primary, emptyList()),
                    ChartSeries("Carburante", MaterialTheme.colorScheme.tertiary, emptyList()),
                ),
            )
            PrimaryButton("Registra intervento", {})
            EmptyState(R.drawable.ic_build, "Stato vuoto che invita all’azione.", title = "Titolo")
        }
    }
}

@Preview(heightDp = 1300)
@Composable
private fun SobrioLightPreview() = Gallery(AppStyle.SOBRIO, ThemeMode.CHIARO)

@Preview(heightDp = 1300)
@Composable
private fun SobrioDarkPreview() = Gallery(AppStyle.SOBRIO, ThemeMode.SCURO)

@Preview(heightDp = 1300)
@Composable
private fun SportivoLightPreview() = Gallery(AppStyle.SPORTIVO, ThemeMode.CHIARO)

@Preview(heightDp = 1300)
@Composable
private fun SportivoDarkPreview() = Gallery(AppStyle.SPORTIVO, ThemeMode.SCURO)
