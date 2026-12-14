package com.example.medtracker.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.compose.ui.res.stringResource
import com.example.medtracker.R
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val digitsFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("ddMMyyyy")

/** "22112026" -> 22.11.2026, либо null если дата неполная/несуществующая */
fun parseDate(digits: String): LocalDate? {
    if (digits.length != 8) return null
    return try {
        val d = digits.substring(0, 2).toInt()
        val m = digits.substring(2, 4).toInt()
        val y = digits.substring(4, 8).toInt()
        if (y !in 1900..2200) null else LocalDate.of(y, m, d)
    } catch (e: Exception) {
        null
    }
}

/** Показывает введённые цифры в виде ДД.ММ.ГГГГ (точки ставятся сами). */
object DateMaskTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val d = text.text.take(8)
        val sb = StringBuilder()
        d.forEachIndexed { i, c ->
            sb.append(c)
            if ((i == 1 || i == 3) && i < d.lastIndex) sb.append('.')
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                when {
                    offset <= 2 -> offset
                    offset <= 4 -> offset + 1
                    else -> offset + 2
                }.coerceAtMost(sb.length)

            override fun transformedToOriginal(offset: Int): Int =
                when {
                    offset <= 2 -> offset
                    offset <= 5 -> offset - 1
                    else -> offset - 2
                }.coerceIn(0, d.length)
        }
        return TransformedText(AnnotatedString(sb.toString()), mapping)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMedicineScreen(
    saving: Boolean,
    onSave: (name: String, photo: Uri?, made: LocalDate, expiry: LocalDate) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }       // уже обрезанный квадрат
    var cropSource by remember { mutableStateOf<Uri?>(null) }  // исходник, который сейчас кадрируется
    var cameraFile by remember { mutableStateOf<File?>(null) } // временный снимок камеры
    var madeDigits by remember { mutableStateOf("") }
    var expiryDigits by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    val made = parseDate(madeDigits)
    val expiry = parseDate(expiryDigits)
    val datesInvalid = made != null && expiry != null && !expiry.isAfter(made)
    val trimmedName = name.trim()
    val nameTooLong = Character.codePointCount(trimmedName, 0, trimmedName.length) > 200
    BackHandler(enabled = saving) {}

    fun closeCrop() {
        cameraFile?.delete()
        cameraFile = null
        cropSource = null
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            cameraFile = null
            cropSource = uri
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (ok && f != null) cropSource = Uri.fromFile(f) else { f?.delete(); cameraFile = null }
    }

    BackHandler(enabled = cropSource != null) { closeCrop() }

    val src = cropSource
    if (src != null) {
        PhotoCropScreen(
            source = src,
            onCancel = { closeCrop() },
            onDone = { cropped ->
                photo?.takeIf { it.scheme == "file" }?.path?.let { File(it).delete() }
                photo = cropped
                closeCrop()
            },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Новый медикамент") },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !saving) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                colors = appTopBarColors(),
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PhotoSquare(photo, Modifier.fillMaxWidth(0.7f))
            Text(
                "Фото сохраняется в квадратной рамке. После съёмки или выбора из галереи вы сами выберете кадр.",
                color = TextSecondary, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val dir = File(context.filesDir, "images").apply { mkdirs() }
                    val file = File(dir, "raw_${System.currentTimeMillis()}.jpg")
                    cameraFile = file
                    camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
                }, enabled = !saving, modifier = Modifier.weight(1f)) { Text("Сфотографировать") }
                AppOutlinedButton(
                    onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !saving,
                    modifier = Modifier.weight(1f),
                ) { Text("Из галереи") }
            }

            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text("Название") },
                singleLine = true, isError = submitted && (name.isBlank() || nameTooLong),
                supportingText = {
                    if (submitted && name.isBlank()) Text("Введите название")
                    if (submitted && nameTooLong) Text(stringResource(R.string.medicine_name_too_long, 200))
                },
                colors = fieldColors(), modifier = Modifier.fillMaxWidth(),
            )
            DateField("Дата производства", madeDigits, submitted) { madeDigits = it }
            DateField("Годен до", expiryDigits, submitted) { expiryDigits = it }
            if (datesInvalid) {
                Text(
                    "Дата «Годен до» должна быть позже даты производства",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                )
            }

            // TODO: кнопка "Распознать с упаковки (ИИ)" — если функционал будет
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = !saving,
                onClick = {
                    submitted = true
                    if (trimmedName.isNotEmpty() && !nameTooLong && made != null && expiry != null && !datesInvalid) {
                        onSave(trimmedName, photo, made, expiry)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (saving) stringResource(R.string.medicine_saving) else "Сохранить") }
        }
    }
}

/** Поле даты: вводятся только цифры, формат ДД.ММ.ГГГГ; справа — календарь. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, digits: String, submitted: Boolean, onChange: (String) -> Unit) {
    var pickerOpen by remember { mutableStateOf(false) }
    val date = parseDate(digits)
    val error = when {
        digits.length == 8 && date == null -> "Такой даты не существует"
        submitted && digits.isEmpty() -> "Введите дату"
        submitted && date == null -> "Формат: ДД.ММ.ГГГГ"
        else -> null
    }

    OutlinedTextField(
        value = digits,
        onValueChange = { new -> onChange(new.filter { it.isDigit() }.take(8)) },
        label = { Text(label) },
        placeholder = { Text("ДД.ММ.ГГГГ") },
        singleLine = true,
        isError = error != null,
        supportingText = { if (error != null) Text(error) },
        visualTransformation = DateMaskTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        trailingIcon = {
            IconButton(onClick = { pickerOpen = true }) { Icon(Icons.Filled.CalendarMonth, "Выбрать в календаре") }
        },
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )

    if (pickerOpen) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickerOpen = false },
            confirmButton = {
                AppTextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        onChange(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().format(digitsFormatter))
                    }
                    pickerOpen = false
                }) { Text("OK") }
            },
            dismissButton = { AppTextButton(onClick = { pickerOpen = false }) { Text("Отмена") } },
        ) { DatePicker(state = state, showModeToggle = false) }
    }
}
