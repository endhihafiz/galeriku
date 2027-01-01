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
import androidx.compose.ui.input.pointer.*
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
fun ViewerScreen(st: AppState, onClose: () -> Unit, onDelete: (MediaItem) -> Unit,
                 onTrash: (List<MediaItem>) -> Unit = {}) {
    val ctx = LocalContext.current
    val items = st.viewerList
    if (items.isEmpty()) { onClose(); return }
    val pager = rememberPagerState(initialPage = st.viewerIndex.coerceIn(0, items.lastIndex)) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<MediaItem?>(null) }
    var menu by remember { mutableStateOf(false) }
    var bottomMenu by remember { mutableStateOf(false) }
    var vaultChoice by remember { mutableStateOf(false) }
    var videoPlaying by remember { mutableStateOf(false) }
    var favBurst by remember { mutableStateOf(0) }
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) { zoomed = false }
    LaunchedEffect(chrome, videoPlaying, current.isVideo) {
        if (chrome && videoPlaying && current.isVideo) { delay(3500); chrome = false } }
    androidx.activity.compose.BackHandler { onClose() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(),
            userScrollEnabled = !zoomed, beyondViewportPageCount = 1) { page ->
            val item = items[page]
            if (item.isVideo) VideoPage(st, item, page == pager.currentPage,
                onTap = { chrome = !chrome },
                onPlayingChange = { if (page == pager.currentPage) videoPlaying = it })
            else ZoomablePhoto(item,
                onTap = { chrome = !chrome },
                onZoomChange = { if (page == pager.currentPage) zoomed = it },
                onDismiss = onClose)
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
                        if (!current.inVault) DropdownMenuItem(text = { Text("Masuk brankas") },
                            leadingIcon = { Icon(Icons.Filled.Lock, null) },
                            onClick = { menu = false; vaultChoice = true })
                        if (!current.isVideo) DropdownMenuItem(
                            text = { Text("Jadikan wallpaper") },
                            leadingIcon = { Icon(Icons.Filled.Wallpaper, null) },
                            onClick = { menu = false
                                scope.launch { val ok = withContext(Dispatchers.IO) {
                                    setWallpaper(ctx, current) }
                                    toast(ctx, if (ok) "Wallpaper diganti" else "Gagal mengganti wallpaper") } })
                        DropdownMenuItem(text = { Text("Buka dengan aplikasi lain") },
                            leadingIcon = { Icon(Icons.Filled.OpenInNew, null) },
                            onClick = { menu = false; openWith(ctx, current) })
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
                    if (current.key() in st.favourites) Color(0xFFF43F5E) else Color.White,
                    burstKey = favBurst, modifier = Modifier.weight(1f)) {
                    if (current.key() !in st.favourites) favBurst++
                    st.toggleFav(current) }
                ViewerAction(Icons.Filled.Share, "Bagikan", modifier = Modifier.weight(1f)) { shareItems(ctx, listOf(current)) }
                ViewerAction(Icons.Filled.Delete, "Hapus", modifier = Modifier.weight(1f)) { onDelete(current) }
                Box(Modifier.weight(1f)) {
                    ViewerAction(Icons.Filled.MoreHoriz, "Lainnya", modifier = Modifier.fillMaxWidth()) { bottomMenu = true }
                    DropdownMenu(bottomMenu, { bottomMenu = false }) {
                        if (!current.isVideo) DropdownMenuItem(text = { Text("Edit foto") },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { bottomMenu = false; st.editorItem = current })
                        if (!current.inVault) DropdownMenuItem(text = { Text("Masuk brankas") },
                            leadingIcon = { Icon(Icons.Filled.Lock, null) },
                            onClick = { bottomMenu = false; vaultChoice = true })
                        DropdownMenuItem(text = { Text("Slideshow") },
                            leadingIcon = { Icon(Icons.Filled.Slideshow, null) },
                            onClick = { bottomMenu = false
                                val photos = items.filter { !it.isVideo }
                                if (photos.isEmpty()) toast(ctx, "Tidak ada foto untuk slideshow")
                                else { st.slideStart = maxOf(0, photos.indexOf(current))
                                    st.slideshow = photos } })
                        if (!current.isVideo) DropdownMenuItem(
                            text = { Text("Jadikan wallpaper") },
                            leadingIcon = { Icon(Icons.Filled.Wallpaper, null) },
                            onClick = { bottomMenu = false
                                scope.launch { val ok = withContext(Dispatchers.IO) {
                                    setWallpaper(ctx, current) }
                                    toast(ctx, if (ok) "Wallpaper diganti" else "Gagal mengganti wallpaper") } })
                        DropdownMenuItem(text = { Text("Detail") },
                            leadingIcon = { Icon(Icons.Filled.Info, null) },
                            onClick = { bottomMenu = false; detail = current })
                    }
                }
            }
        }
        detail?.let { DetailDialog(it) { detail = null } }
        if (vaultChoice) VaultChoiceDialog(1,
            onDismiss = { vaultChoice = false },
            onCopy = { vaultChoice = false
                scope.launch { val ok = withContext(Dispatchers.IO) {
                    Vault.copyIn(ctx, listOf(current)) }
                    st.snackbar = Pair(if (ok.isNotEmpty()) "Disalin ke brankas"
                        else "Gagal menyalin ke brankas", null) } },
            onMove = { vaultChoice = false
                scope.launch { val ok = withContext(Dispatchers.IO) {
                    Vault.copyIn(ctx, listOf(current)) }
                    if (ok.isNotEmpty()) onTrash(ok)
                    else st.snackbar = Pair("Gagal memindah ke brankas", null) } })
    }
}

@Composable
fun ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector,
                           label: String, tint: Color = Color.White, burstKey: Int = 0,
                           modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scale = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(burstKey) { if (burstKey > 0) {
        scale.animateTo(1.45f, androidx.compose.animation.core.tween(140))
        scale.animateTo(1f, androidx.compose.animation.core.tween(220)) } }
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() }
        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = tint, modifier = Modifier.graphicsLayer {
            scaleX = scale.value; scaleY = scale.value })
        Text(label, color = Color.White, fontSize = 12.sp)
    }
}

fun openWith(ctx: android.content.Context, item: MediaItem) {
    val uri = if (item.inVault) VaultProvider.uriFor(File(item.vaultPath)) else item.uri
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, item.mime.ifEmpty { if (item.isVideo) "video/*" else "image/*" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    try { ctx.startActivity(Intent.createChooser(intent, "Buka dengan")) }
    catch (e: Exception) { toast(ctx, "Tidak ada aplikasi lain untuk membuka ini") }
}
fun setWallpaper(ctx: android.content.Context, item: MediaItem): Boolean = try {
    val bmp = decodeScaled(ctx, item, 2400) ?: return false
    android.app.WallpaperManager.getInstance(ctx).setBitmap(bmp); true
} catch (e: Exception) { false }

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
            if (item.width > 0 && item.height > 0) DetailRow("Resolusi",
                "%.1f MP".format(item.width.toLong() * item.height / 1_000_000.0))
        } },
        confirmButton = { Button(onClick = onDismiss) { Text("Tutup") } },
        dismissButton = { val ctx = LocalContext.current
            TextButton(onClick = {
                val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("nama", item.name))
                toast(ctx, "Nama disalin") }) { Text("Salin nama") } })
}
@Composable
fun DetailRow(label: String, value: String) {
    Row { Text(label, Modifier.width(84.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp)
        Text(value, Modifier.weight(1f), fontSize = 14.sp) }
}

@Composable
fun ZoomablePhoto(item: MediaItem, onTap: () -> Unit, onZoomChange: (Boolean) -> Unit,
                  onDismiss: () -> Unit = {}) {
    val ctx = LocalContext.current
    var scale by remember(item.key()) { mutableStateOf(1f) }
    var offset by remember(item.key()) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var dragY by remember(item.key()) { mutableStateOf(0f) }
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
            // Satu detektor khusus agar tidak berebut dengan HorizontalPager:
            // - 1 jari & skala 1 & dominan horizontal: TIDAK dikonsumsi -> pager
            //   menerima geseran untuk next/previous. (detectTransformGestures
            //   lama menelan pan satu jari sehingga foto tidak bisa digeser.)
            // - 1 jari & zoom: pan foto, dikonsumsi.
            // - 1 jari & skala 1 & dominan vertikal ke bawah: geser-tutup.
            // - 2 jari: cubit zoom focal-anchored, dikonsumsi.
            val slop = viewConfiguration.touchSlop
            awaitPointerEventScope {
                var start: Offset? = null
                var prev: Offset? = null
                var prevCentroid: Offset? = null
                var prevSpan = 0f
                var dismissing = false
                var horizontalLocked = false
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size >= 2) {
                        val centroid = pressed.fold(Offset.Zero) { a, c -> a + c.position } /
                            pressed.size.toFloat()
                        val span = pressed.maxOf { (it.position - centroid).getDistance() } * 2f
                        val pc = prevCentroid
                        if (pc != null && prevSpan > 0f && span > 0f) {
                            val zoom = span / prevSpan
                            val pan = centroid - pc
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val focal = centroid - center
                            var newOffset = offset + pan + focal * (1 - newScale / scale)
                            if (newScale <= 1.01f) newOffset = Offset.Zero
                            scale = newScale; offset = clampOffset(newScale, newOffset)
                            onZoomChange(scale > 1.01f)
                        }
                        prevCentroid = centroid; prevSpan = span
                        start = null; prev = null; dismissing = false; dragY = 0f
                        pressed.forEach { it.consume() }
                    } else if (pressed.size == 1) {
                        prevCentroid = null; prevSpan = 0f
                        val change = pressed[0]
                        if (start == null) { start = change.position; prev = change.position }
                        val delta = change.position - (prev ?: change.position)
                        val total = change.position - (start ?: change.position)
                        when {
                            scale > 1.01f -> {
                                offset = clampOffset(scale, offset + delta)
                                change.consume()
                            }
                            dismissing -> {
                                dragY = (dragY + delta.y).coerceAtLeast(0f)
                                change.consume()
                            }
                            horizontalLocked -> Unit // biarkan pager yang menangani
                            abs(total.x) > slop && abs(total.x) >= abs(total.y) ->
                                horizontalLocked = true // next/previous: jangan konsumsi
                            total.y > slop && total.y > abs(total.x) * 1.5f -> {
                                dismissing = true
                                dragY = total.y.coerceAtLeast(0f)
                                change.consume()
                            }
                            else -> Unit // belum jelas arahnya: jangan konsumsi
                        }
                        prev = change.position
                    } else {
                        if (dismissing && dragY > 220f) onDismiss() else dragY = 0f
                        start = null; prev = null
                        prevCentroid = null; prevSpan = 0f
                        dismissing = false; horizontalLocked = false
                    }
                }
            }
        }, Alignment.Center) {
        AsyncImage(ImageRequest.Builder(ctx).data(item.uri).crossfade(true).build(),
            item.name, Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y + dragY
                alpha = 1f - (dragY / 900f).coerceIn(0f, 0.55f) },
            contentScale = ContentScale.Fit)
    }
}

@Composable
fun VideoPage(st: AppState, item: MediaItem, active: Boolean, onTap: () -> Unit,
              onPlayingChange: (Boolean) -> Unit = {}) {
    val ctx = LocalContext.current
    val player = remember(item.key()) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri)); prepare()
            repeatMode = if (st.prefs.videoLoop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            playWhenReady = active && st.prefs.videoAutoplay
        }
    }
    DisposableEffect(item.key()) { onDispose { player.release() } }
    LaunchedEffect(active) {
        if (active && st.prefs.videoAutoplay) player.play() else if (!active) player.pause() }
    var playing by remember { mutableStateOf(true) }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(item.duration) }
    var speed by remember { mutableStateOf(1f) }
    var showControls by remember { mutableStateOf(true) }
    var seekHint by remember { mutableStateOf<String?>(null) }
    var buffering by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    var landscape by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) error = false }
            override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
                error = true; buffering = false }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying; onPlayingChange(isPlaying) }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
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
        if (buffering && !error) CircularProgressIndicator(color = Color.White)
        if (error) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Video tidak bisa diputar", color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Button(onClick = { error = false; buffering = true; player.prepare(); player.play() }) {
                Text("Coba lagi") }
        }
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
                    Text(fmtDuration(scrubbing?.let { (it * duration).toLong() } ?: position),
                        color = Color.White, fontSize = 13.sp,
                        fontWeight = if (scrubbing != null) FontWeight.Bold else FontWeight.Normal)
                    Slider(value = scrubbing ?: if (duration > 0) position.toFloat() / duration else 0f,
                        onValueChange = { scrubbing = it },
                        onValueChangeFinished = {
                            scrubbing?.let { player.seekTo((it * duration).toLong()) }
                            scrubbing = null },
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
                        speed = when (speed) { 0.25f -> 0.5f; 0.5f -> 1f; 1f -> 1.5f; 1.5f -> 2f; else -> 0.25f }
                        player.setPlaybackSpeed(speed) }) {
                        Text("${speed}×", color = Color.White, fontWeight = FontWeight.Bold) }
                    VideoBtn(if (muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                        if (muted) "Bunyikan" else "Bisukan") {
                        muted = !muted; player.volume = if (muted) 0f else 1f }
                    VideoBtn(Icons.Filled.PictureInPictureAlt, "PiP") {
                        st.activity.enterPip(item.width, item.height) }
                    VideoBtn(if (landscape) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                        "Layar penuh") {
                        landscape = !landscape
                        st.activity.requestedOrientation = if (landscape)
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
                }
            }
        }
    }
}
@Composable
fun VideoBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, label, tint = Color.White) }
}
