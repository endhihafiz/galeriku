package com.endhito.galeriku

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import android.provider.MediaStore
import android.view.WindowManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import kotlin.math.abs

@Composable
fun SlideshowScreen(st: AppState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(st.slideshow) }
    var index by remember { mutableStateOf(st.slideStart.coerceIn(0, maxOf(0, items.lastIndex))) }
    var playing by remember { mutableStateOf(true) }
    var interval by remember { mutableStateOf(4) }
    var shuffle by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        st.activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { st.activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    androidx.activity.compose.BackHandler { onClose() }
    LaunchedEffect(playing, interval, index) {
        if (playing && items.isNotEmpty()) { delay(interval * 1000L)
            index = (index + 1) % items.size }
    }
    LaunchedEffect(chrome, playing) { if (chrome && playing) { delay(3600); chrome = false } }
    val current = items.getOrNull(index)
    Box(Modifier.fillMaxSize().background(Color.Black)
        .pointerInput(Unit) {
            detectTapGestures(onTap = { playing = !playing; chrome = true })
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(onDragEnd = { }) { change, drag ->
                if (abs(drag) > 60) {
                    index = (index + if (drag < 0) 1 else -1 + items.size) % items.size
                    change.consume()
                }
            }
        }, Alignment.Center) {
        if (current != null) {
            val kenBurns = remember { Animatable(1f) }
            LaunchedEffect(index) {
                kenBurns.snapTo(1f)
                kenBurns.animateTo(1.08f, tween(interval * 1000 + 600, easing = LinearEasing)) }
            Crossfade(current.key(), animationSpec = tween(600), label = "slide") { key ->
                val item = items.firstOrNull { it.key() == key } ?: current
                AsyncImage(ImageRequest.Builder(ctx).data(item.uri).size(1600).build(),
                    item.name, Modifier.fillMaxSize().graphicsLayer {
                        scaleX = kenBurns.value; scaleY = kenBurns.value },
                    contentScale = ContentScale.Crop)
            }
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter),
            enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Black.copy(0.65f), Color.Transparent)))
                .statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, "Tutup", tint = Color.White) }
                Text(if (current != null) "${index + 1} / ${items.size} · ${dateLabel(current.dateAdded)}"
                    else "", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(), exit = fadeOut()) {
            Row(Modifier.fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(0.65f))))
                .navigationBarsPadding().padding(vertical = 14.dp),
                Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                VideoBtn(Icons.Filled.SkipPrevious, "Sebelumnya") {
                    index = (index - 1 + items.size) % items.size }
                Box(Modifier.size(60.dp).clip(CircleShape).background(Color.Black.copy(0.55f))
                    .clickable { playing = !playing }, Alignment.Center) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (playing) "Jeda" else "Putar", Modifier.size(34.dp), Color.White) }
                VideoBtn(Icons.Filled.SkipNext, "Berikutnya") { index = (index + 1) % items.size }
                TextButton(onClick = {
                    interval = when (interval) { 4 -> 3; 3 -> 5; 5 -> 10; else -> 3 } }) {
                    Text("$interval dtk", color = Color.White, fontWeight = FontWeight.Bold) }
                TextButton(onClick = {
                    shuffle = !shuffle
                    if (shuffle) { val cur = items[index]
                        items = items.shuffled(); index = items.indexOf(cur) }
                }) { Text(if (shuffle) "Acak (aktif)" else "Acak",
                    color = if (shuffle) MaterialTheme.colorScheme.primary else Color.White,
                    fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ---------------- Editor foto ----------------
@Composable
fun EditorScreen(st: AppState, item: MediaItem, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var history by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var ratio by remember { mutableStateOf<Float?>(null) }
    var offsetPct by remember { mutableStateOf(0f) }
    var saving by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var brightness by remember { mutableStateOf(0f) }
    var contrast by remember { mutableStateOf(0f) }
    var saturation by remember { mutableStateOf(0f) }
    val adjusted = brightness != 0f || contrast != 0f || saturation != 0f
    fun colorMatrix(): android.graphics.ColorMatrix {
        val m = android.graphics.ColorMatrix()
        val sat = android.graphics.ColorMatrix(); sat.setSaturation(1f + saturation / 100f)
        m.postConcat(sat)
        val c = 1f + contrast / 100f
        val t = (1f - c) * 128f + brightness * 1.28f
        m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
            c,0f,0f,0f,t, 0f,c,0f,0f,t, 0f,0f,c,0f,t, 0f,0f,0f,1f,0f)))
        return m
    }
    fun applyAdjustments(bmp: Bitmap): Bitmap {
        if (!adjusted) return bmp
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint().apply {
            colorFilter = android.graphics.ColorMatrixColorFilter(colorMatrix()) }
        canvas.drawBitmap(bmp, 0f, 0f, paint); return out
    }
    LaunchedEffect(item.key()) {
        bitmap = withContext(Dispatchers.IO) { decodeScaled(ctx, item, 4096) } }
    fun push(new: Bitmap) {
        bitmap?.let { history = (history + it).takeLast(6) }; bitmap = new }
    fun applyCrop(): Bitmap? {
        val bmp = bitmap ?: return null
        val r = ratio ?: return bmp
        val cur = bmp.width.toFloat() / bmp.height
        val w: Int; val h: Int
        if (cur > r) { h = bmp.height; w = (h * r).toInt() } else { w = bmp.width; h = (w / r).toInt() }
        val maxX = bmp.width - w; val maxY = bmp.height - h
        val x = ((offsetPct + 100) / 200 * maxX).toInt().coerceIn(0, maxX)
        val y = ((offsetPct + 100) / 200 * maxY).toInt().coerceIn(0, maxY)
        return Bitmap.createBitmap(bmp, x, y, w, h)
    }
    androidx.activity.compose.BackHandler {
        if (history.isNotEmpty() || adjusted || ratio != null) confirmDiscard = true else onDone() }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (history.isNotEmpty() || adjusted || ratio != null) confirmDiscard = true else onDone() }) {
                Icon(Icons.Filled.Close, "Tutup", tint = Color.White) }
            Text("Edit foto", color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            IconButton(onClick = {
                if (history.isNotEmpty()) { bitmap = history.last(); history = history.dropLast(1) }
            }, enabled = history.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Urungkan",
                    tint = if (history.isNotEmpty()) Color.White else Color.Gray) }
            Button(onClick = {
                val bmp = applyCrop()?.let { applyAdjustments(it) } ?: return@Button
                saving = true
                scope.launch { val ok = withContext(Dispatchers.IO) { saveEdited(ctx, item, bmp) }
                    saving = false
                    toast(ctx, if (ok) "Salinan tersimpan di album GaleriKu"
                        else "Gagal menyimpan, foto asli tidak diubah")
                    if (ok) onDone() }
            }, enabled = bitmap != null && !saving) {
                if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Simpan salinan") }
            Spacer(Modifier.width(8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            val bmp = bitmap
            if (bmp == null) CircularProgressIndicator()
            else Image(bmp.asImageBitmap(), item.name, Modifier.fillMaxSize().padding(16.dp),
                contentScale = ContentScale.Fit,
                colorFilter = if (adjusted) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix(colorMatrix().array)) else null)
        }
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())) {
                val ratios = listOf<Pair<String, Float?>>("Asli" to null, "1:1" to 1f,
                    "4:3" to 4f / 3, "3:4" to 3f / 4, "16:9" to 16f / 9, "9:16" to 9f / 16)
                ratios.forEach { (label, r) ->
                    FilterChip(selected = ratio == r, onClick = { ratio = r },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.White, selectedLabelColor = Color.Black,
                            selectedContainerColor = Color.White)) }
            }
            AdjustSlider("Kecerahan", brightness) { brightness = it }
            AdjustSlider("Kontras", contrast) { contrast = it }
            AdjustSlider("Saturasi", saturation) { saturation = it }
            if (ratio != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Geser crop", color = Color.White, fontSize = 13.sp)
                Slider(offsetPct, { offsetPct = it }, valueRange = -100f..100f,
                    modifier = Modifier.weight(1f)) }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                EditorBtn(Icons.Filled.RotateLeft, "Putar kiri") {
                    bitmap?.let { push(transform(it, -90f, false, false)) } }
                EditorBtn(Icons.Filled.RotateRight, "Putar kanan") {
                    bitmap?.let { push(transform(it, 90f, false, false)) } }
                EditorBtn(Icons.Filled.Flip, "Balik H") {
                    bitmap?.let { push(transform(it, 0f, true, false)) } }
                EditorBtn(Icons.Filled.Flip, "Balik V") {
                    bitmap?.let { push(transform(it, 0f, false, true)) } }
                EditorBtn(Icons.Filled.RestartAlt, "Atur ulang") {
                    scope.launch { bitmap = withContext(Dispatchers.IO) {
                        decodeScaled(ctx, item, 4096) }; history = emptyList(); ratio = null
                        brightness = 0f; contrast = 0f; saturation = 0f } }
            }
            Text("Foto asli tidak diubah; hasil disimpan sebagai salinan baru.",
                color = Color.White.copy(0.7f), fontSize = 12.sp)
        }
    }
    if (confirmDiscard) AlertDialog(onDismissRequest = { confirmDiscard = false },
        title = { Text("Buang perubahan?") },
        text = { Text("Editan yang belum disimpan akan hilang.") },
        confirmButton = { Button(onClick = { confirmDiscard = false; onDone() },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
            Text("Buang") } },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Lanjut edit") } })
}
@Composable
fun AdjustSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(76.dp))
        Slider(value, onChange, valueRange = -60f..60f, modifier = Modifier.weight(1f))
        Text("${value.toInt()}", color = Color.White, fontSize = 12.sp,
            modifier = Modifier.width(32.dp))
    }
}
@Composable
fun RowScope.EditorBtn(icon: androidx.compose.ui.graphics.vector.ImageVector,
                       label: String, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onClick() }
        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = Color.White)
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}
fun transform(bmp: Bitmap, rotate: Float, flipH: Boolean, flipV: Boolean): Bitmap {
    val m = Matrix().apply {
        if (rotate != 0f) postRotate(rotate)
        postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f) }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}
fun decodeScaled(ctx: android.content.Context, item: MediaItem, maxPx: Int): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(item.uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxPx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        ctx.contentResolver.openInputStream(item.uri)?.use {
            BitmapFactory.decodeStream(it, null, opts) }
    } catch (e: Exception) { null }
}
fun saveEdited(ctx: android.content.Context, item: MediaItem, bmp: Bitmap): Boolean {
    val png = item.mime == "image/png"
    val base = item.name.substringBeforeLast('.')
    val name = "${base}_edit_${System.currentTimeMillis()}.${if (png) "png" else "jpg"}"
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(MediaStore.MediaColumns.MIME_TYPE, if (png) "image/png" else "image/jpeg")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/GaleriKu")
            put(MediaStore.MediaColumns.IS_PENDING, 1) }
    }
    val uri = ctx.contentResolver.insert(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val ok = ctx.contentResolver.openOutputStream(uri)?.use { out ->
            bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, out)
        } ?: false
        if (!ok) { ctx.contentResolver.delete(uri, null, null); false }
        else {
            if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.update(uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            true }
    } catch (e: Exception) {
        try { ctx.contentResolver.delete(uri, null, null) } catch (e2: Exception) { }; false }
}
