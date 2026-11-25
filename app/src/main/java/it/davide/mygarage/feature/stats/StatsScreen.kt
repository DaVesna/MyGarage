package it.davide.mygarage.feature.stats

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
fun StatsScreen() {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(stringResource(R.string.nav_stats)) },
    ) { padding ->
        EmptyState(R.drawable.ic_bar_chart, stringResource(R.string.stats_empty), Modifier.padding(padding))
    }
}
