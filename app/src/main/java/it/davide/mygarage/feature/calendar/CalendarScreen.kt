package it.davide.mygarage.feature.calendar

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import it.davide.mygarage.R
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.EmptyState

@Composable
fun CalendarScreen() {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.nav_calendar)) },
    ) { padding ->
        EmptyState(R.drawable.ic_calendar_month, stringResource(R.string.calendar_empty), Modifier.padding(padding))
    }
}
