package it.davide.mygarage.feature.event

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import it.davide.mygarage.R
import it.davide.mygarage.core.common.AppMessages
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.data.AttachmentStorage
import it.davide.mygarage.core.data.CatalogRepository
import it.davide.mygarage.core.data.DeleteImpact
import it.davide.mygarage.core.data.EventRepository
import it.davide.mygarage.core.data.VehicleRepository
import it.davide.mygarage.core.database.Attachment
import it.davide.mygarage.core.database.EventItem
import it.davide.mygarage.core.database.EventWithDetails
import it.davide.mygarage.core.database.Vehicle
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTopBar
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.LabelDot
import it.davide.mygarage.core.designsystem.SectionTitle
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.designsystem.parseHexColor
import it.davide.mygarage.core.domain.catalog.InterventionInfo
import it.davide.mygarage.core.model.Category
import it.davide.mygarage.core.navigation.AttachmentRoute
import it.davide.mygarage.core.navigation.EventFormRoute
import it.davide.mygarage.core.navigation.EventRoute
import it.davide.mygarage.core.navigation.LocalAppNav
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Titolo mostrato: quello scritto, oppure "prima voce e altre N". */
@Composable
fun eventTitle(e: EventWithDetails, types: Map<Long, InterventionInfo>): String {
    e.event.title?.let { return it }
    val items = e.sortedItems
    val first = items.firstOrNull()?.let { types[it.interventionTypeId]?.name } ?: return stringResource(R.string.fab_event)
    val others = items.size - 1
    return if (others <= 0) first else LocalResources.current.getQuantityString(R.plurals.event_and_others, others, first, others)
}

fun eventCategory(e: EventWithDetails, types: Map<Long, InterventionInfo>): Category? =
    e.sortedItems.firstOrNull()?.let { types[it.interventionTypeId]?.category }

data class EventDetailState(
    val event: EventWithDetails,
    val vehicle: Vehicle?,
    val types: Map<Long, InterventionInfo>,
)

@HiltViewModel
class EventViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val events: EventRepository,
    private val storage: AttachmentStorage,
    private val messages: AppMessages,
    catalog: CatalogRepository,
    vehicles: VehicleRepository,
) : ViewModel() {
    val id = savedState.toRoute<EventRoute>().id

    val state = combine(events.observeOne(id), catalog.typesById, vehicles.observeAll()) { e, types, vs ->
        e?.let { EventDetailState(it, vs.firstOrNull { v -> v.id == it.event.vehicleId }, types) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _impact = MutableStateFlow<DeleteImpact?>(null)
    val impact = _impact.asStateFlow()

    fun askDelete() {
        viewModelScope.launch { _impact.value = events.deleteImpact(id) }
    }

    fun cancelDelete() {
        _impact.value = null
    }

    fun delete(onDone: () -> Unit) {
        _impact.value = null
        viewModelScope.launch {
            // Prima si lascia la schermata: altrimenti per un attimo resterebbe vuota.
            onDone()
            events.delete(id)
            messages.show(R.string.event_deleted)
        }
    }

    fun file(name: String): File = storage.file(name)

    fun noAppForFile() = messages.show(R.string.attachment_no_app)
}

@Composable
fun EventScreen(viewModel: EventViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val impact by viewModel.impact.collectAsStateWithLifecycle()
    val s = state
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(stringResource(R.string.event_detail), onBack = nav::back) {
                if (s != null) {
                    AppIconButton(
                        R.drawable.ic_edit, stringResource(R.string.event_edit),
                        { nav.go(EventFormRoute(s.event.event.vehicleId, s.event.event.id)) },
                    )
                    AppIconButton(R.drawable.ic_delete, stringResource(R.string.delete), viewModel::askDelete)
                }
            }
        },
    ) { padding ->
        if (s == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        ) {
            Summary(s)
            SectionTitle(stringResource(R.string.event_items), Modifier.padding(horizontal = 16.dp))
            s.event.sortedItems.forEach { item ->
                ItemDetail(item, s.types[item.interventionTypeId])
                ThinDivider(Modifier.padding(start = 56.dp))
            }
            s.event.event.notes?.let {
                SectionTitle(stringResource(R.string.field_notes), Modifier.padding(horizontal = 16.dp))
                Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
            Attachments(s.event.attachments, viewModel)
        }
    }
    impact?.let { i ->
        val extra = listOfNotNull(
            if (i.componentsKept) stringResource(R.string.event_delete_components_kept) else null,
            if (i.reopensReminders) stringResource(R.string.event_delete_reopens) else null,
            if (i.remindersKept) stringResource(R.string.event_delete_reminders_kept) else null,
        )
        ConfirmDialog(
            title = stringResource(R.string.event_delete_title),
            text = (listOf(stringResource(R.string.event_delete_text)) + extra).joinToString("\n\n"),
            confirmLabel = stringResource(R.string.event_delete_confirm),
            destructive = true,
            onConfirm = { viewModel.delete(nav::back) },
            onDismiss = viewModel::cancelDelete,
        )
    }
}

@Composable
private fun Summary(s: EventDetailState) {
    val e = s.event
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        s.vehicle?.let { v ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                LabelDot(parseHexColor(v.labelColor))
                Spacer(Modifier.width(8.dp))
                Text(v.name, style = MaterialTheme.typography.titleSmall)
            }
        }
        Text(eventTitle(e, s.types), style = MaterialTheme.typography.headlineSmall)
        Text(
            listOfNotNull(Format.date(e.event.date), e.km?.let { Format.km(it) }).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        e.costCents?.let {
            Text(Format.money(it), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
        val who = listOfNotNull(e.event.execution?.let { stringResource(it.label) }, e.event.workshopName).joinToString(", ")
        if (who.isNotEmpty()) {
            Text(who, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ItemDetail(item: EventItem, type: InterventionInfo?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
        AppIcon(
            (type?.category ?: Category.CONTROLLI).icon, Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(type?.name.orEmpty(), style = MaterialTheme.typography.bodyLarge)
            val quantity = item.quantity?.let { listOfNotNull(Format.quantity(it), item.quantityUnit).joinToString(" ") }
            listOfNotNull(item.partLabel, quantity, item.notes).forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item.costCents?.let { Text(Format.money(it), style = MaterialTheme.typography.bodyLarge) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Attachments(list: List<Attachment>, viewModel: EventViewModel) {
    if (list.isEmpty()) return
    val nav = LocalAppNav.current
    val context = LocalContext.current
    SectionTitle(stringResource(R.string.event_section_attachments), Modifier.padding(horizontal = 16.dp))
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        list.forEach { a ->
            val file = viewModel.file(a.fileName)
            AttachmentThumb(file, a.originalName, a.isImage, onClick = {
                if (a.isImage) {
                    nav.go(AttachmentRoute(a.id))
                } else if (!AppFiles.open(context, file, a.originalName, a.mimeType)) {
                    viewModel.noAppForFile()
                }
            })
        }
    }
}

@HiltViewModel
class AttachmentViewModel @Inject constructor(
    savedState: SavedStateHandle,
    events: EventRepository,
    storage: AttachmentStorage,
) : ViewModel() {
    private val _file = MutableStateFlow<Pair<File, String>?>(null)
    val file = _file.asStateFlow()

    init {
        viewModelScope.launch {
            events.attachment(savedState.toRoute<AttachmentRoute>().id)?.let {
                _file.value = storage.file(it.fileName) to it.originalName
            }
        }
    }
}

/** Immagine a tutto schermo, con zoom a due dita e doppio tocco. */
@Composable
fun AttachmentScreen(viewModel: AttachmentViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val file by viewModel.file.collectAsStateWithLifecycle()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { _, zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + pan * scale
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        file?.let { (f, name) ->
            AsyncImage(
                f, name,
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        })
                    }
                    .transformable(transform)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentScale = ContentScale.Fit,
            )
        }
        FilledTonalIconButton(nav::back, Modifier.statusBarsPadding().padding(8.dp)) {
            AppIcon(R.drawable.ic_close, contentDescription = stringResource(R.string.close))
        }
    }
}
