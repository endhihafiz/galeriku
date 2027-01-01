package com.endhito.galeriku

import android.content.Intent
import android.os.Build
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.abs

@Composable
fun ViewerScreen(st: AppState, onClose: () -> Unit, onDelete: (MediaItem) -> Unit) {
    val ctx = LocalContext.current
    val items = st.viewerList
    if (items.isEmpty()) { onClose(); return }
    val pager = rememberPagerState(initialPage = st.viewerIndex.coerceIn(0, items.lastIndex)) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<MediaItem?>(null) }
    var menu by remember { mutableStateOf(false) }
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    val scope = rememberCoroutineScope()
    androidx.activity.compose.BackHandler { onClose() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(),
            userScrollEnabled = !zoomed, beyondViewportPageCount = 1) { page ->
            val item = items[page]
            if (item.isVideo) VideoPage(st, item, page == pager.currentPage,
                onTap = { chrome = !chrome })
            else ZoomablePhoto(item,
                onTap = { chrome = !chrome },
                onZoomChange = { if (page == pager.currentPage) zoomed = it })
        }
        // Chrome atas
        AnimatedVisibility(chrome && !st.activity.inPip, Modifier.align(Alignment.TopCenter),
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it }) {
            Row(Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(0.65f), Color.Transparent)))
                .statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(dateLabel(current.dateAdded), color = Color.White,
                        fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(current.bucket.ifEmpty { "Galeri" }, color = Color.White.copy(0.75f),
                        fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { detail = current }) {
                    Icon(Icons.Filled.Info, "Detail", tint = Color.White) }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, "Menu", tint = Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        if (!current.isVideo) DropdownMenuItem(
                            text = { Text("Edit foto") },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; st.editorItem = current })
                        DropdownMenuItem(text = { Text("Masuk brankas") },
                            leadingIcon = { Icon(Icons.Filled.Lock, null) },
                            onClick = { menu = false
                                scope.launch { val ok = withContext(Dispatchers.IO) {
                                    Vault.copyIn(ctx, listOf(current)) }
                                    st.snackbar = Pair(if (ok.isNotEmpty()) "Disalin ke brankas"
                                        else "Gagal menyalin ke brankas", null) } })
                        DropdownMenuItem(text = { Text("Slideshow") },
                            leadingIcon = { Icon(Icons.Filled.Slideshow, null) },
                            onClick = { menu = false
                                val photos = items.filter { !it.isVideo }
                                if (photos.isEmpty()) toast(ctx, "Tidak ada foto untuk slideshow")
                                else { st.slideStart = maxOf(0, photos.indexOf(current))
                                    st.slideshow = photos } })
                        DropdownMenuItem(text = { Text("Detail") },
                            leadingIcon = { Icon(Icons.Filled.Info, null) },
                            onClick = { menu = false; detail = current })
                    }
                }
            }
        }
        // Chrome bawah: satu baris aksi
        AnimatedVisibility(chrome && !st.activity.inPip, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn() + slideInVertically { it }, exit = fadeOut() + slideOutVertically { it }) {
            Row(Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.65f))))
                .navigationBarsPadding().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                ViewerAction(if (current.key() in st.favourites) Icons.Filled.Favorite
                    else Icons.Filled.FavoriteBorder, "Favorit",
                    if (current.key() in st.favourites) Color(0xFFF43F5E) else Color.White) {
                    st.toggleFav(current) }
                ViewerAction(Icons.Filled.Share, "Bagikan") { shareItems(ctx, listOf(current)) }
                ViewerAction(Icons.Filled.Delete, "Hapus") { onDelete(current) }
            }
        }
        detail?.let { DetailDialog(it) { detail = null } }
    }
}

@Composable
fun RowScope.ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector,
                           label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onClick() }
        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = tint)
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
fun DetailDialog(item: MediaItem, onDismiss: () -> Unit) {
    val fmt = java.text.SimpleDateFormat("EEEE, d MMMM yyyy · HH:mm", java.util.Locale("id", "ID"))
    AlertDialog(onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Detail", maxLines = 1) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DetailRow("Nama", item.name)
            DetailRow("Tanggal", fmt.format(java.util.Date(item.dateAdded * 1000)))
            DetailRow("Album", item.bucket.ifEmpty { "Lainnya" })
            if (item.path.isNotEmpty()) DetailRow("Lokasi", item.path)
            DetailRow("Ukuran", fmtSize(item.size))
            if (item.width > 0) DetailRow("Dimensi", "${item.width} × ${item.height}")
            if (item.isVideo) DetailRow("Durasi", fmtDuration(item.duration))
            DetailRow("Jenis", item.mime.ifEmpty { "-" })
        } },
        confirmButton = { Button(onClick = onDismiss) { Text("Tutup") } })
}
@Composable
fun DetailRow(label: String, value: String) {
    Row { Text(label, Modifier.width(84.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp)
        Text(value, Modifier.weight(1f), fontSize = 14.sp) }
}

@Composable
fun ZoomablePhoto(item: MediaItem, onTap: () -> Unit, onZoomChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    var scale by remember(item.key()) { mutableStateOf(1f) }
    var offset by remember(item.key()) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val animScale = remember { androidx.compose.animation.core.Animatable(1f) }
    val animOffsetX = remember { androidx.compose.animation.core.Animatable(0f) }
    val animOffsetY = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = rememberCoroutineScope()
    fun clampOffset(s: Float, o: Offset): Offset {
        val maxX = maxOf(0f, size.width * (s - 1) / 2)
        val maxY = maxOf(0f, size.height * (s - 1) / 2)
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }
        .pointerInput(item.key()) {
            detectTapGestures(
                onTap = { onTap() },
                onDoubleTap = { tap ->
                    scope.launch {
                        if (scale > 1.01f) {
                            launch { animScale.animateTo(1f) { scale = value } }
                            launch { animOffsetX.animateTo(0f) { offset = Offset(value, offset.y) } }
                            animOffsetY.animateTo(0f) { offset = Offset(offset.x, value) }
                            scale = 1f; offset = Offset.Zero; onZoomChange(false)
                        } else {
                            val target = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dest = clampOffset(target, (center - tap) * (target - 1))
                            launch { animScale.animateTo(target) { scale = value } }
                            launch { animOffsetX.animateTo(dest.x) { offset = Offset(value, offset.y) } }
                            animOffsetY.animateTo(dest.y) { offset = Offset(offset.x, value) }
                            scale = target; offset = dest; onZoomChange(true)
                        }
                    }
                })
        }
        .pointerInput(item.key()) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                if (zoom != 1f || scale > 1f) {
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    // Titik di bawah jari tetap di bawah jari (focal-anchored)
                    val focal = centroid - center
                    var newOffset = offset + pan + focal * (1 - newScale / scale)
                    if (newScale <= 1.01f) { newOffset = Offset.Zero }
                    scale = newScale; offset = clampOffset(newScale, newOffset)
                    onZoomChange(scale > 1.01f)
                }
            }
        }, Alignment.Center) {
        AsyncImage(ImageRequest.Builder(ctx).data(item.uri).crossfade(true).build(),
            item.name, Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y },
            contentScale = ContentScale.Fit)
    }
}

@Composable
fun VideoPage(st: AppState, item: MediaItem, active: Boolean, onTap: () -> Unit) {
    val ctx = LocalContext.current
    val player = remember(item.key()) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri)); prepare()
            playWhenReady = active
        }
    }
    DisposableEffect(item.key()) { onDispose { player.release() } }
    LaunchedEffect(active) { if (active) player.play() else player.pause() }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(item.duration) }
    var speed by remember { mutableStateOf(1f) }
    var showControls by remember { mutableStateOf(true) }
    var seekHint by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(active) {
        while (active) { position = player.currentPosition
            if (player.duration > 0) duration = player.duration
            playing = player.isPlaying; delay(250) }
    }
    LaunchedEffect(showControls, playing) {
        if (showControls && playing) { delay(3500); showControls = false } }
    Box(Modifier.fillMaxSize().background(Color.Black)
        .pointerInput(item.key()) {
            detectTapGestures(
                onTap = { showControls = !showControls; onTap() },
                onDoubleTap = { tap ->
                    val delta = if (tap.x < size.width / 2) -10_000L else 10_000L
                    player.seekTo((player.currentPosition + delta).coerceAtLeast(0))
                    seekHint = if (delta < 0) "−10 dtk" else "+10 dtk"
                })
        }, Alignment.Center) {
        AndroidView({ c -> PlayerView(c).apply {
            this.player = player; useController = false
            setShutterBackgroundColor(android.graphics.Color.BLACK) } },
            Modifier.fillMaxSize())
        seekHint?.let { hint ->
            LaunchedEffect(hint) { delay(700); seekHint = null }
            Box(Modifier.align(if (hint.startsWith("−")) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(32.dp).clip(CircleShape).background(Color.Black.copy(0.55f))
                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(hint, color = Color.White, fontWeight = FontWeight.Bold) }
        }
        AnimatedVisibility(showControls && !st.activity.inPip, Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 76.dp), enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmtDuration(position), color = Color.White, fontSize = 13.sp)
                    Slider(value = if (duration > 0) position.toFloat() / duration else 0f,
                        onValueChange = { player.seekTo((it * duration).toLong()) },
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary))
                    Text(fmtDuration(duration), color = Color.White, fontSize = 13.sp)
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    VideoBtn(Icons.Filled.Replay10, "Mundur 10 detik") {
                        player.seekTo(maxOf(0, player.currentPosition - 10_000)) }
                    Box(Modifier.size(60.dp).clip(CircleShape)
                        .background(Color.Black.copy(0.55f))
                        .clickable { if (player.isPlaying) player.pause() else player.play() },
                        Alignment.Center) {
                        Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            if (playing) "Jeda" else "Putar", Modifier.size(34.dp), Color.White) }
                    VideoBtn(Icons.Filled.Forward10, "Maju 10 detik") {
                        player.seekTo(player.currentPosition + 10_000) }
                    TextButton(onClick = {
                        speed = when (speed) { 0.5f -> 1f; 1f -> 1.5f; 1.5f -> 2f; else -> 0.5f }
                        player.setPlaybackSpeed(speed) }) {
                        Text("${speed}×", color = Color.White, fontWeight = FontWeight.Bold) }
                    VideoBtn(Icons.Filled.PictureInPictureAlt, "PiP") { st.activity.enterPip() }
                    VideoBtn(Icons.Filled.Fullscreen, "Layar penuh") {
                        st.activity.requestedOrientation =
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        toast(ctx, "Putar HP untuk layar penuh; tombol kembali untuk potret") }
                }
            }
        }
    }
}
@Composable
fun VideoBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, label, tint = Color.White) }
}
