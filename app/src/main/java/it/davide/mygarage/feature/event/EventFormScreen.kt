package it.davide.mygarage.feature.event

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import it.davide.mygarage.core.common.Parse
import it.davide.mygarage.core.designsystem.AppIcon
import it.davide.mygarage.core.designsystem.AppIconButton
import it.davide.mygarage.core.designsystem.AppTextField
import it.davide.mygarage.core.designsystem.AutocompleteField
import it.davide.mygarage.core.designsystem.ChoiceChips
import it.davide.mygarage.core.designsystem.ConfirmDialog
import it.davide.mygarage.core.designsystem.DateField
import it.davide.mygarage.core.designsystem.DecimalField
import it.davide.mygarage.core.designsystem.FormAction
import it.davide.mygarage.core.designsystem.FormScaffold
import it.davide.mygarage.core.designsystem.FormSection
import it.davide.mygarage.core.designsystem.KmField
import it.davide.mygarage.core.designsystem.ThinDivider
import it.davide.mygarage.core.designsystem.controlShape
import it.davide.mygarage.core.designsystem.icon
import it.davide.mygarage.core.designsystem.label
import it.davide.mygarage.core.model.Execution
import it.davide.mygarage.core.navigation.LocalAppNav
import it.davide.mygarage.feature.vehicle.KmConflictDialog
import java.io.File

@Composable
fun EventFormScreen(viewModel: EventFormViewModel = hiltViewModel()) {
    val nav = LocalAppNav.current
    val s by viewModel.state.collectAsStateWithLifecycle()
    val types by viewModel.types.collectAsStateWithLifecycle()
    val workshops by viewModel.workshops.collectAsStateWithLifecycle()
    val queue by viewModel.editQueue.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    var editingKey by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(s.done) { if (s.done) nav.close() }
    LaunchedEffect(queue, editingKey, picking) {
        if (editingKey == null && !picking) {
            queue.firstOrNull()?.let {
                editingKey = it
                viewModel.consumeQueued(it)
            }
        }
    }

    FormScaffold(
        title = stringResource(if (s.isNew) R.string.event_new else R.string.event_edit),
        saveLabel = stringResource(if (s.isNew) R.string.event_register else R.string.event_save),
        onSave = { viewModel.save() },
        onClose = {
            viewModel.discard()
            nav.back()
        },
        dirty = s.dirty,
        saveEnabled = !s.loading && !s.saving && !s.importing,
    ) {
        if (s.loading) return@FormScaffold
        ItemsSection(s, { picking = true }, { editingKey = it }, viewModel::removeItem)
        FormSection(stringResource(R.string.event_section_when))
        DateField(
            s.date, { v -> if (v != null) viewModel.edit { it.copy(date = v) } }, stringResource(R.string.field_date),
        )
        KmField(
            s.km, { v -> viewModel.edit { it.copy(km = v, kmTouched = true) } },
            error = if (s.kmError) stringResource(R.string.event_km_error) else null,
            supporting = if (s.kmRequired) null else stringResource(R.string.event_km_optional),
        )
        FormSection(stringResource(R.string.event_section_cost))
        val sum = s.itemsSum
        DecimalField(
            s.total,
            { v -> viewModel.edit { it.copy(total = v, totalTouched = true) } },
            stringResource(R.string.event_total),
            supporting = if (sum != null && Parse.cents(s.total) != sum) {
                stringResource(R.string.event_items_sum, Format.money(sum))
            } else {
                null
            },
        )
        ChoiceChips(
            Execution.entries, s.execution, { stringResource(it.label) },
            { v -> viewModel.edit { it.copy(execution = v) } }, allowNone = true,
            icon = { if (it == Execution.OFFICINA) R.drawable.ic_storefront else R.drawable.ic_home_repair_service },
        )
        if (s.execution != Execution.FAI_DA_TE) {
            AutocompleteField(
                s.workshop, { v -> viewModel.edit { it.copy(workshop = v) } }, workshops,
                stringResource(R.string.event_workshop),
            )
        }
        FormSection(stringResource(R.string.event_section_details))
        AppTextField(
            s.title, { v -> viewModel.edit { it.copy(title = v) } }, stringResource(R.string.event_title),
            supporting = stringResource(R.string.event_title_hint),
        )
        AppTextField(
            s.notes, { v -> viewModel.edit { it.copy(notes = v) } }, stringResource(R.string.field_notes), singleLine = false,
        )
        AttachmentsSection(s, viewModel)
    }

    if (picking) {
        s.vehicle?.let { v ->
            TypePickerSheet(
                types, v.type, s.items.map { it.type.id }.toSet(), viewModel::createCustom,
                onDone = {
                    picking = false
                    viewModel.addTypes(it)
                },
                onDismiss = { picking = false },
            )
        }
    }
    editingKey?.let { key ->
        val item = s.items.firstOrNull { it.key == key }
        if (item != null) {
            ItemSheet(item, viewModel::updateItem) { editingKey = null }
        } else {
            editingKey = null
        }
    }
    Dialogs(s, viewModel)
}

@Composable
private fun Dialogs(s: EventFormState, viewModel: EventFormViewModel) {
    if (s.conflicts.isNotEmpty()) {
        KmConflictDialog(s.conflicts, { viewModel.save(force = true) }, viewModel::dismissConflicts)
    }
    val proposal = s.proposals.firstOrNull()
    if (proposal != null) {
        ConfirmDialog(
            title = stringResource(R.string.event_close_reminder_title, proposal.title),
            text = stringResource(R.string.event_close_reminder_text),
            confirmLabel = stringResource(R.string.event_close_reminder_yes),
            dismissLabel = stringResource(R.string.event_close_reminder_no),
            onConfirm = { viewModel.answerProposal(true) },
            onDismiss = { viewModel.answerProposal(false) },
        )
    } else if (s.offerInspection) {
        ConfirmDialog(
            title = stringResource(R.string.inspection_offer_title),
            text = stringResource(R.string.inspection_offer_text),
            confirmLabel = stringResource(R.string.inspection_offer_yes),
            dismissLabel = stringResource(R.string.inspection_offer_no),
            onConfirm = { viewModel.answerInspection(true) },
            onDismiss = { viewModel.answerInspection(false) },
        )
    }
}

@Composable
private fun ItemsSection(s: EventFormState, onAdd: () -> Unit, onEdit: (Long) -> Unit, onRemove: (Long) -> Unit) {
    if (s.items.isNotEmpty()) {
        Surface(
            Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                s.items.forEachIndexed { i, item ->
                    if (i > 0) ThinDivider(Modifier.padding(start = 52.dp))
                    ItemRow(item, { onEdit(item.key) }, { onRemove(item.key) })
                }
            }
        }
    }
    FormAction(
        stringResource(if (s.items.isEmpty()) R.string.event_add_items else R.string.event_add_more_items),
        R.drawable.ic_add, onAdd,
    )
    if (s.itemsError) {
        Text(
            stringResource(R.string.event_items_error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ItemRow(item: ItemUi, onEdit: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).heightIn(min = 56.dp).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(item.type.category.icon, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(item.type.name, style = MaterialTheme.typography.bodyLarge)
            val mountedSet = item.stored.firstOrNull { it.component.id == item.mountExistingId }
            val part = if (mountedSet != null) {
                stringResource(R.string.item_mounts, setLabel(mountedSet.component))
            } else {
                listOf(item.brand, item.model, item.spec).filter { it.isNotBlank() }.joinToString(" ")
            }
            val detail = listOfNotNull(
                part.ifBlank { null },
                Parse.cents(item.cost)?.let { Format.money(it) },
            ).joinToString(" · ")
            Text(
                detail.ifEmpty { stringResource(R.string.item_add_details) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AppIconButton(R.drawable.ic_close, stringResource(R.string.item_remove, item.type.name), onRemove)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentsSection(s: EventFormState, viewModel: EventFormViewModel) {
    val context = LocalContext.current
    val photoName = stringResource(R.string.attachment_photo_name)
    val fileName = stringResource(R.string.attachment_file_name)
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) {
        viewModel.importFiles(it, photoName)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        viewModel.importFiles(it, fileName)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = cameraPath
        if (ok && path != null) viewModel.importFiles(listOf(Uri.fromFile(File(path))), photoName)
    }

    FormSection(stringResource(R.string.event_section_attachments))
    if (s.visibleAttachments.isNotEmpty() || s.newFiles.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.visibleAttachments.forEach { a ->
                AttachmentThumb(viewModel.file(a.fileName), a.originalName, a.isImage, { viewModel.removeAttachment(a) })
            }
            s.newFiles.forEach { f ->
                AttachmentThumb(viewModel.file(f.fileName), f.originalName, f.isImage, { viewModel.removeNewFile(f) })
            }
        }
    }
    if (s.importing) LinearProgressIndicator(Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AttachChip(R.string.attach_camera, R.drawable.ic_photo_camera) {
            val file = viewModel.newCameraFile()
            cameraPath = file.absolutePath
            runCatching { camera.launch(AppFiles.uri(context, file)) }
        }
        AttachChip(R.string.attach_gallery, R.drawable.ic_image) {
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        AttachChip(R.string.attach_file, R.drawable.ic_attach_file) {
            files.launch(arrayOf("application/pdf", "image/*"))
        }
    }
}

@Composable
private fun AttachChip(label: Int, icon: Int, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = { AppIcon(icon, Modifier.size(18.dp)) },
        shape = controlShape,
    )
}

/** Anteprima di un allegato: immagine, oppure icona e nome per i PDF. */
@Composable
fun AttachmentThumb(
    file: File,
    name: String,
    isImage: Boolean,
    onRemove: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Box(
        Modifier.width(104.dp).aspectRatio(1f).clip(controlShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            if (isImage) {
                AsyncImage(file, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Column(
                    Modifier.fillMaxSize().padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    AppIcon(R.drawable.ic_picture_as_pdf, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(
                        name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (onRemove != null) {
            FilledTonalIconButton(onRemove, Modifier.align(Alignment.TopEnd)) {
                AppIcon(
                    R.drawable.ic_close, Modifier.size(18.dp), stringResource(R.string.attachment_remove, name),
                )
            }
        }
    }
}
