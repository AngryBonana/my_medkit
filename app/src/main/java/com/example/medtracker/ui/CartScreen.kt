package com.example.medtracker.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.medtracker.data.CartItem
import com.example.medtracker.data.CheckoutEvent
import com.example.medtracker.data.MedicineViewModel
import com.example.medtracker.data.ShoppingNotifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartScreen(vm: MedicineViewModel) {
    val cart by vm.cart.collectAsState()
    val loading by vm.checkoutLoading.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Разрешение на уведомления (Android 13+): после ответа в любом случае продолжаем переход в магазин
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.checkout()
    }
    fun startCheckout() {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.checkout()
    }
    var confirmClear by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<CartItem?>(null) }

    // Результат "Перейти в магазин"
    LaunchedEffect(Unit) {
        vm.checkoutEvents.collect { event ->
            when (event) {
                is CheckoutEvent.Open -> {
                    // 1) уведомление со списком того, что нужно заказать
                    val shown = ShoppingNotifier.show(context, event.lines)
                    if (!shown) {
                        scope.launch { snackbar.showSnackbar("Уведомления отключены — список в уведомление не отправлен") }
                    }
                    // 2) переход в магазин «Горздрав» в Яндекс Еде
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(event.url)))
                    } catch (e: ActivityNotFoundException) {
                        snackbar.showSnackbar("Не удалось открыть ссылку")
                    }
                }
                is CheckoutEvent.Failed -> snackbar.showSnackbar("Не удалось перейти в магазин. Попробуйте позже")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Корзина") },
                actions = {
                    if (cart.isNotEmpty()) AppTextButton(onClick = { confirmClear = true }) { Text("Очистить") }
                },
                colors = appTopBarColors(),
            )
        },
        bottomBar = {
            if (cart.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Button(
                        onClick = { startCheckout() },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) {
                        if (loading) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text("Перейти в магазин")
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        if (cart.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Корзина пуста\nВключите «Шопинг режим» в «Моей аптечке» и добавьте препараты",
                    color = TextSecondary, textAlign = TextAlign.Center,
                )
            }
        } else {
            Column(Modifier.padding(padding)) {
                val total = cart.sumOf { it.quantity }
                Text(
                    "Позиций: ${cart.size} · Всего: $total шт.",
                    color = TextSecondary, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
                )
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(cart, key = { it.key }) { item ->
                        CartItemCard(
                            item,
                            onPlus = { vm.incrementCart(item.key) },
                            onMinus = { if (item.quantity > 1) vm.decrementCart(item.key) else toRemove = item },
                            onDelete = { toRemove = item },
                        )
                    }
                }
            }
        }
    }

    toRemove?.let { item ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("Убрать из корзины?") },
            text = { Text("«${item.name}» будет убран из корзины.") },
            confirmButton = {
                TextButton(
                    onClick = { vm.removeFromCart(item.key); toRemove = null },
                    colors = ButtonDefaults.textButtonColors(contentColor = StatusRed),
                ) { Text("Убрать") }
            },
            dismissButton = { AppTextButton(onClick = { toRemove = null }) { Text("Отмена") } },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистить корзину?") },
            text = { Text("Все товары будут убраны из корзины.") },
            confirmButton = {
                TextButton(
                    onClick = { vm.clearCart(); confirmClear = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = StatusRed),
                ) { Text("Очистить") }
            },
            dismissButton = { AppTextButton(onClick = { confirmClear = false }) { Text("Отмена") } },
        )
    }
}

/** Одна карточка на товар; количество одинаковых — в счётчике. */
@Composable
private fun CartItemCard(item: CartItem, onPlus: () -> Unit, onMinus: () -> Unit, onDelete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlineColor),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PhotoSquare(item.photoUri, Modifier.size(88.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMinus) { Icon(Icons.Filled.Remove, "Меньше", tint = TextPrimary) }
                    Text(
                        "${item.quantity}", style = MaterialTheme.typography.titleMedium, color = TextPrimary,
                        textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 28.dp),
                    )
                    IconButton(onClick = onPlus) { Icon(Icons.Filled.Add, "Больше", tint = TextPrimary) }
                }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Убрать из корзины", tint = TextPrimary) }
        }
    }
}
