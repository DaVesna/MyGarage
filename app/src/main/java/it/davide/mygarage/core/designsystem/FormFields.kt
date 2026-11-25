package it.davide.mygarage.core.designsystem

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import it.davide.mygarage.R
import it.davide.mygarage.core.common.Format
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Schermata di form a tutto schermo: barra con chiusura, contenuto scorrevole, pulsante in basso. */
@Composable
fun FormScaffold(
    title: String,
    saveLabel: String,
    onSave: () -> Unit,
    onClose: () -> Unit,
    dirty: Boolean,
    modifier: Modifier = Modifier,
    saveEnabled: Boolean = true,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val close = { if (dirty) confirmDiscard = true else onClose() }
    BackHandler(enabled = dirty) { confirmDiscard = true }
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title, onBack = close, closeIcon = true, actions = { actions() }) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                PrimaryButton(
                    saveLabel,
                    onSave,
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    enabled = saveEnabled,
                )
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = stringResource(R.string.discard_title),
            text = stringResource(R.string.discard_text),
            confirmLabel = stringResource(R.string.discard_confirm),
            dismissLabel = stringResource(R.string.discard_keep),
            onConfirm = {
                confirmDiscard = false
                onClose()
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supporting: String? = null,
    suffix: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    imeAction: ImeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        suffix = suffix?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType, capitalization = capitalization, imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }, onDone = { focus.clearFocus() }),
        visualTransformation = visualTransformation,
        trailingIcon = trailing,
        shape = controlShape,
    )
}

/** Campo km: solo cifre, con il punto delle migliaia mostrato mentre si scrive. */
@Composable
fun KmField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(R.string.field_km),
    error: String? = null,
    supporting: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    AppTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(7)) },
        label = label,
        modifier = modifier,
        error = error,
        supporting = supporting,
        suffix = stringResource(R.string.km_suffix),
        keyboardType = KeyboardType.Number,
        imeAction = imeAction,
        visualTransformation = ThousandsTransformation,
    )
}

/** Campo numerico con virgola: importi, quantità, prezzi. */
@Composable
fun DecimalField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String? = stringResource(R.string.euro_suffix),
    error: String? = null,
    supporting: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    AppTextField(
        value = value,
        onValueChange = { text -> onValueChange(text.filter { it.isDigit() || it == ',' || it == '.' }.take(12)) },
        label = label,
        modifier = modifier,
        error = error,
        supporting = supporting,
        suffix = suffix,
        keyboardType = KeyboardType.Decimal,
        imeAction = imeAction,
    )
}

object ThousandsTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = StringBuilder()
        // Posizione nel testo formattato di ogni carattere originale.
        val positions = IntArray(raw.length + 1)
        raw.forEachIndexed { i, c ->
            if (i > 0 && (raw.length - i) % 3 == 0) out.append('.')
            positions[i] = out.length
            out.append(c)
        }
        positions[raw.length] = out.length
        return TransformedText(
            AnnotatedString(out.toString()),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = positions[offset.coerceIn(0, raw.length)]
                override fun transformedToOriginal(offset: Int): Int =
                    positions.indexOfFirst { it >= offset }.let { if (it < 0) raw.length else it }
            },
        )
    }
}

/** Campo data che apre il calendario. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    value: LocalDate?,
    onValueChange: (LocalDate?) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    clearable: Boolean = false,
    error: String? = null,
    supporting: String? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    // Il tocco può durare meno di un frame: si ascolta il rilascio invece dello stato "premuto".
    LaunchedEffect(interactions) {
        interactions.interactions.collect { if (it is PressInteraction.Release) open = true }
    }
    OutlinedTextField(
        value = value?.let(Format::date).orEmpty(),
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        trailingIcon = {
            if (clearable && value != null) {
                AppIconButton(R.drawable.ic_close, stringResource(R.string.clear_value), { onValueChange(null) })
            } else {
                AppIconButton(R.drawable.ic_event, stringResource(R.string.choose_date), { open = true })
            }
        },
        interactionSource = interactions,
        shape = controlShape,
    )
    if (open) {
        DatePickDialog(value ?: LocalDate.now(), { onValueChange(it) }, { open = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // Il DatePicker lavora in UTC: la conversione passa sempre da lì per non spostare il giorno.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        yearRange = 1950..2100,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) { DatePicker(state) }
    }
}

/** Scelta da un elenco; con [allowNone] si può tornare a "nessuna scelta". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> DropdownField(
    value: T?,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onValueChange: (T?) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    allowNone: Boolean = false,
    error: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            value = value?.let { optionLabel(it) }.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            shape = controlShape,
        )
        ExposedDropdownMenu(open, { open = false }) {
            if (allowNone) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.none_option)) },
                    onClick = {
                        onValueChange(null)
                        open = false
                    },
                )
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onValueChange(option)
                        open = false
                    },
                )
            }
        }
    }
}

/** Testo libero con suggerimenti dai valori già usati. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutocompleteField(
    value: String,
    onValueChange: (String) -> Unit,
    suggestions: List<String>,
    label: String,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val matches = remember(value, suggestions) {
        suggestions.filter { it.contains(value.trim(), ignoreCase = true) && it != value }.take(5)
    }
    ExposedDropdownMenuBox(open && matches.isNotEmpty(), { open = it }, modifier) {
        AppTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                open = true
            },
            label = label,
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(open && matches.isNotEmpty(), { open = false }) {
            matches.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onValueChange(option)
                        open = false
                    },
                )
            }
        }
    }
}

/** Scelta singola con chip che vanno a capo. Se [allowNone], un secondo tocco toglie la scelta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    allowNone: Boolean = false,
    icon: ((T) -> Int)? = null,
) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(if (allowNone && option == selected) null else option) },
                label = { Text(label(option)) },
                shape = controlShape,
                leadingIcon = icon?.let { { AppIcon(it(option), Modifier.size(18.dp)) } },
            )
        }
    }
}

/** Riga di chip che scorre in orizzontale, per i filtri. */
@Composable
fun ChipScrollRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/** Intestazione di una sezione di form. */
@Composable
fun FormSection(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Testo cliccabile a tutta larghezza, per azioni secondarie nei form. */
@Composable
fun FormAction(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = controlShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}
