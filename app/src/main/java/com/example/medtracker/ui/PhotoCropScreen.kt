package com.example.medtracker.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import com.example.medtracker.R
import kotlin.math.roundToInt

private const val OUTPUT_SIZE = 1024

/** Загружает фото с учётом EXIF-поворота (важно для снимков с камеры). */
fun loadBitmap(context: Context, uri: Uri, maxSide: Int = 2048): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                val k = maxSide.toFloat() / longest
                decoder.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
            }
        }
    } else {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val orientation = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (bmp != null && degrees != 0f) {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
        } else bmp
    }
} catch (e: Exception) {
    null
}

/** Рисует кадр (квадрат) в файл 1024x1024 — ровно то, что пользователь видел в рамке. */
private fun exportSquare(context: Context, bmp: Bitmap, scale: Float, offset: Offset, framePx: Float): Uri {
    val k = OUTPUT_SIZE / framePx
    val out = Bitmap.createBitmap(OUTPUT_SIZE, OUTPUT_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawColor(android.graphics.Color.WHITE)
    val w = bmp.width * scale * k
    val h = bmp.height * scale * k
    val left = (OUTPUT_SIZE - w) / 2f + offset.x * k
    val top = (OUTPUT_SIZE - h) / 2f + offset.y * k
    canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    val jpeg = ByteArrayOutputStream()
    try {
        for (quality in listOf(90, 75, 55, 35, 15)) {
            jpeg.reset()
            if (!out.compress(Bitmap.CompressFormat.JPEG, quality, jpeg)) throw IOException("JPEG export failed")
            if (jpeg.size() <= 512 * 1024) break
        }
    } finally {
        out.recycle()
    }
    if (jpeg.size() > 512 * 1024) throw IOException("JPEG exceeds sync limit")
    val dir = File(context.filesDir, "images").apply { mkdirs() }
    val file = File(dir, "med_${UUID.randomUUID()}.jpg")
    try {
        FileOutputStream(file).use(jpeg::writeTo)
    } catch (error: IOException) {
        file.delete()
        throw error
    }
    return Uri.fromFile(file)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoCropScreen(source: Uri, onCancel: () -> Unit, onDone: (Uri) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(source) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(source) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val saveError = stringResource(R.string.medicine_photo_save_error)

    LaunchedEffect(source) {
        bitmap = withContext(Dispatchers.IO) { loadBitmap(context, source) }
        loading = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Выберите кадр") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Отмена") }
                },
                colors = appTopBarColors(),
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val bmp = bitmap
        when {
            loading -> Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            bmp == null -> Column(
                Modifier.padding(padding).fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Не удалось открыть фото")
                Spacer(Modifier.height(12.dp))
                Button(onClick = onCancel) { Text("Назад") }
            }
            else -> CropContent(bmp, saving, Modifier.padding(padding)) { scale, offset, framePx ->
                scope.launch {
                    saving = true
                    try {
                        val uri = withContext(Dispatchers.IO) { exportSquare(context, bmp, scale, offset, framePx) }
                        onDone(uri)
                    } catch (_: IOException) {
                        snackbar.showSnackbar(saveError)
                    } finally {
                        saving = false
                    }
                }
            }
        }
    }
}

@Composable
private fun CropContent(
    bmp: Bitmap,
    saving: Boolean,
    modifier: Modifier,
    onConfirm: (scale: Float, offset: Offset, framePx: Float) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().navigationBarsPadding()) {
        val density = LocalDensity.current
        val frameColor = OutlineColor
        val frameDp = minOf(maxWidth - 32.dp, maxHeight - 200.dp).coerceAtLeast(120.dp)
        val framePx = with(density) { frameDp.toPx() }

        // Минимум — фото целиком влезает в квадрат (упаковка не режется, пока вы сами не приблизите)
        val containScale = minOf(framePx / bmp.width, framePx / bmp.height)
        val maxScale = maxOf(framePx / bmp.width, framePx / bmp.height) * 4f

        var scale by remember(bmp, framePx) { mutableFloatStateOf(containScale) }
        var offset by remember(bmp, framePx) { mutableStateOf(Offset.Zero) }

        fun clampOffset(o: Offset, s: Float): Offset {
            val mx = maxOf(0f, (bmp.width * s - framePx) / 2f)
            val my = maxOf(0f, (bmp.height * s - framePx) / 2f)
            return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
        }

        Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "Двигайте и масштабируйте фото двумя пальцами. Рамка — квадрат, её нельзя менять. " +
                    "В списке и в карточке фото показывается в точно такой же рамке.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))

            Canvas(
                Modifier
                    .size(frameDp)
                    .clipToBounds()
                    .pointerInput(bmp, framePx) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(containScale, maxScale)
                            val center = Offset(framePx / 2f, framePx / 2f)
                            val imgCenter = center + offset
                            val newCenter = centroid + pan - (centroid - imgCenter) * (newScale / scale)
                            offset = clampOffset(newCenter - center, newScale)
                            scale = newScale
                        }
                    },
            ) {
                drawRect(Color.White)
                val w = bmp.width * scale
                val h = bmp.height * scale
                drawImage(
                    image = bmp.asImageBitmap(),
                    dstOffset = IntOffset(
                        ((size.width - w) / 2f + offset.x).roundToInt(),
                        ((size.height - h) / 2f + offset.y).roundToInt(),
                    ),
                    dstSize = IntSize(w.roundToInt(), h.roundToInt()),
                )
                // сетка 3x3 для удобства
                val gridColor = Color.Black.copy(alpha = 0.25f)
                for (i in 1..2) {
                    val p = size.width * i / 3f
                    drawLine(gridColor, Offset(p, 0f), Offset(p, size.height), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, p), Offset(size.width, p), 1.dp.toPx())
                }
                drawRect(frameColor, size = Size(size.width, size.height), style = Stroke(3.dp.toPx()))
            }

            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onConfirm(scale, offset, framePx) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                else Text("Готово")
            }
        }
    }
}

/** Временный файл для снимка с камеры. */
fun newRawPhotoFile(context: Context): File {
    val dir = File(context.filesDir, "images").apply { mkdirs() }
    return File(dir, "raw_${System.currentTimeMillis()}.jpg")
}

fun fileProviderUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
