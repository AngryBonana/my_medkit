package com.example.medtracker.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.medtracker.data.*
import java.io.File

/**
 * Квадратная рамка для фото. Само фото уже сохранено квадратным, поэтому
 * здесь оно только масштабируется (ContentScale.Fit) и никогда не обрезается.
 */
@Composable
fun PhotoSquare(uri: Uri?, modifier: Modifier = Modifier) {
    Box(
        modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, OutlineColor),
        contentAlignment = Alignment.Center,
    ) {
        if (uri != null) {
            AsyncImage(
                model = uri, contentDescription = "Фото упаковки",
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Filled.Medication, contentDescription = null, tint = OutlineColor)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicineListScreen(vm: MedicineViewModel, onAddClick: () -> Unit) {
    val context = LocalContext.current
    val allMeds by vm.items.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.statusFilter.collectAsStateWithLifecycle()
    val shopping by vm.shoppingMode.collectAsStateWithLifecycle()
    val cart by vm.cart.collectAsStateWithLifecycle()
    val list = vm.visible(allMeds, query, filter)
    val cartQty = cart.associate { it.key to it.quantity }
    var toDelete by remember { mutableStateOf<Medicine?>(null) }
    var selectedId by remember { mutableStateOf<String?>(null) } // открытая карточка с деталями

    // Прикрепление фото к уже созданной карточке без фото
    var attachId by remember { mutableStateOf<String?>(null) }
    var cropSource by remember { mutableStateOf<Uri?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    fun closeCrop() {
        cameraFile?.delete()
        cameraFile = null
        cropSource = null
        attachId = null
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            cameraFile = null
            cropSource = uri
        } else attachId = null
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (ok && f != null) cropSource = Uri.fromFile(f) else { f?.delete(); cameraFile = null; attachId = null }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Моя аптечка") },
                actions = {
                    FilledTonalButton(
                        onClick = { vm.setShoppingMode(!shopping) },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(
                            if (shopping) Icons.Filled.Visibility else Icons.Filled.ShoppingCart,
                            contentDescription = null, modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (shopping) "Режим просмотра" else "Шопинг режим")
                    }
                },
                colors = appTopBarColors(),
            )
        },
        floatingActionButton = {
            if (!shopping) ExtendedFloatingActionButton(onClick = onAddClick) { Text("+ Добавить") }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(Modifier.padding(padding)) {
            // Поиск по названию (сортировка всегда по сроку годности, выбрать её нельзя)
            OutlinedTextField(
                value = query,
                onValueChange = vm::setQuery,
                placeholder = { Text("Поиск по названию") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Filled.Close, "Очистить поиск") }
                    }
                },
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = filter == null, onClick = { vm.setStatusFilter(null) }, label = { Text("Все") })
                ExpiryStatus.values().forEach { s ->
                    FilterChip(
                        selected = filter == s,
                        onClick = { vm.setStatusFilter(if (filter == s) null else s) },
                        label = { Text(s.label()) },
                    )
                }
            }

            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val searching = query.isNotBlank() || filter != null
                    Text(if (searching) "Ничего не найдено" else "Здесь пока пусто", color = TextSecondary)
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 10.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), // место под подсветку
                ) {
                    items(list, key = { it.id }) { med ->
                        MedicineCard(med, onClick = { selectedId = med.id }) {
                            if (shopping) {
                                val qty = cartQty[cartKey(med.name)] ?: 0
                                IconButton(onClick = { vm.addToCart(med) }) {
                                    BadgedBox(badge = {
                                        if (qty > 0) Badge(
                                            containerColor = OutlineColor,
                                            contentColor = MaterialTheme.colorScheme.background,
                                        ) { Text(qty.toString()) }
                                    }) {
                                        Icon(Icons.Filled.AddShoppingCart, "Добавить в корзину", tint = TextPrimary)
                                    }
                                }
                            } else {
                                IconButton(onClick = { toDelete = med }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    allMeds.firstOrNull { it.id == selectedId }?.let { med ->
        MedicineDetailDialog(
            med = med,
            onDismiss = { selectedId = null },
            onTakePhoto = {
                attachId = med.id
                val file = newRawPhotoFile(context)
                cameraFile = file
                camera.launch(fileProviderUri(context, file))
            },
            onPickPhoto = {
                attachId = med.id
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
        )
    }

    // Кадрирование фото поверх всего экрана (включая нижнюю панель)
    cropSource?.let { src ->
        Dialog(
            onDismissRequest = { closeCrop() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            PhotoCropScreen(
                source = src,
                onCancel = { closeCrop() },
                onDone = { cropped ->
                    attachId?.let { vm.setPhoto(it, cropped) }
                    closeCrop()
                },
            )
        }
    }

    toDelete?.let { med ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить медикамент?") },
            text = { Text("«${med.name}» будет удалён из вашей аптечки. Если он уже в корзине, там он останется.") },
            confirmButton = {
                TextButton(
                    onClick = { vm.delete(med.id); toDelete = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = StatusRed),
                ) { Text("Удалить") }
            },
            dismissButton = { AppTextButton(onClick = { toDelete = null }) { Text("Отмена") } },
        )
    }
}

@Composable
fun MedicineCard(med: Medicine, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val status = med.status()
    val color = status.color()
    val textColor = status.textColor()
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, color), // тонкая рамка
        colors = CardDefaults.cardColors(containerColor = CardColor),
        modifier = Modifier.fillMaxWidth().glow(color), // подсветка того же цвета
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PhotoSquare(med.photoUri, Modifier.size(88.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    med.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(med.remainingText(), color = textColor, fontWeight = FontWeight.Medium)
                Text(
                    "Годен до: ${med.expiryDate.format(dateFormatter)}",
                    style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                )
            }
            trailing()
        }
    }
}
