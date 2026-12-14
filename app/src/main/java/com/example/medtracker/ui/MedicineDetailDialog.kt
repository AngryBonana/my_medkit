package com.example.medtracker.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.medtracker.data.Medicine

/** Карточка препарата по центру поверх списка (фон под ней затемняется самим Dialog). */
@Composable
fun MedicineDetailDialog(
    med: Medicine,
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
) {
    val status = med.status()
    val color = status.color()
    val textColor = status.textColor()

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, color),
            colors = CardDefaults.cardColors(containerColor = CardColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        med.name,
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                        color = TextPrimary, modifier = Modifier.weight(1f).padding(top = 8.dp),
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Закрыть", tint = TextPrimary) }
                }
                Spacer(Modifier.height(8.dp))

                ZoomablePhoto(med.photoUri, Modifier.fillMaxWidth())
                if (med.photoUri != null) {
                    Text(
                        "Двумя пальцами или двойным касанием — увеличить",
                        style = MaterialTheme.typography.bodySmall, color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (med.photoUri == null) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onTakePhoto, modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text("Снять фото", maxLines = 1) }
                        AppOutlinedButton(onClick = onPickPhoto, modifier = Modifier.weight(1f)) {
                            Text("Из галереи", maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(color, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(status.label(), color = textColor, fontWeight = FontWeight.SemiBold)
                }
                Text(med.remainingText(), color = textColor, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(8.dp))
                InfoRow("Дата производства", med.manufactureDate.format(dateFormatter))
                InfoRow("Годен до", med.expiryDate.format(dateFormatter))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * Квадратное фото, которое можно увеличивать щипком, двигать, и сбрасывать/увеличивать двойным касанием.
 * Увеличенное фото обрезается границей рамки (внутри карточки), исходник при этом не меняется.
 */
@Composable
private fun ZoomablePhoto(uri: Uri?, modifier: Modifier = Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableStateOf(IntSize.Zero) }
    val maxScale = 5f

    fun clamp(o: Offset, s: Float): Offset {
        val mx = frame.width * (s - 1f) / 2f
        val my = frame.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(
        modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, OutlineColor)
            .clipToBounds()
            .onSizeChanged { frame = it },
        contentAlignment = Alignment.Center,
    ) {
        if (uri == null) {
            Icon(Icons.Filled.Medication, contentDescription = null, tint = OutlineColor, modifier = Modifier.size(48.dp))
            return@Box
        }
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(uri).size(coil.size.Size.ORIGINAL).build(),
            contentDescription = "Фото упаковки",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, maxScale)
                        val c = centroid - Offset(frame.width / 2f, frame.height / 2f)
                        val newOffset = c + pan - (c - offset) * (newScale / scale)
                        offset = if (newScale <= 1f) Offset.Zero else clamp(newOffset, newScale)
                        scale = newScale
                    }
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
