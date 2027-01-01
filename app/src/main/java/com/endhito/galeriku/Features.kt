package com.endhito.galeriku

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.util.Calendar
import kotlin.random.Random

@Composable
fun SubScreen(st: AppState, reload: () -> Unit, onDelete: (List<MediaItem>) -> Unit) {
    val sub = st.sub ?: return
    Column(Modifier.fillMaxSize()) {
        TopBar(when (sub) {
            Sub.Brankas -> "Brankas"; Sub.Tersembunyi -> "Folder tersembunyi"
            Sub.Duplikat -> "Duplikat"; Sub.FileBesar -> "File besar"
            Sub.Kenangan -> "Kenangan"; Sub.Sampah -> "Sampah"; Sub.Statistik -> "Statistik"
        }, onBack = { st.sub = null; st.vaultUnlocked = false; st.selection = emptySet() })
        Box(Modifier.weight(1f)) {
            when (sub) {
                Sub.Brankas -> VaultScreen(st)
                Sub.Tersembunyi -> HiddenScreen(st)
                Sub.Duplikat -> DuplicatesScreen(st, onDelete)
                Sub.FileBesar -> LargeFilesScreen(st, onDelete)
                Sub.Kenangan -> MemoriesScreen(st)
                Sub.Sampah -> TrashScreen(st, reload)
                Sub.Statistik -> StatsScreen(st)
            }
        }
    }
}

// ---------------- Brankas ----------------
@Composable
fun VaultScreen(st: AppState) {
    val ctx = LocalContext.current
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var pinDialog by remember { mutableStateOf<String?>(null) } // "buat" | "masuk" | "ganti"
    var confirmDelete by remember { mutableStateOf<MediaItem?>(null) }
    val scope = rememberCoroutineScope()
    fun refresh() { scope.launch { items = withContext(Dispatchers.IO) { Vault.list(ctx) } } }
    LaunchedEffect(st.vaultUnlocked) { if (st.vaultUnlocked) refresh() }

    if (!st.vaultUnlocked) {
        Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center,
            Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Lock, null, Modifier.size(72.dp), MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(20.dp))
            Text("Brankas terkunci", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Foto dan video di sini hanya bisa dibuka dengan sidik jari atau PIN. " +
                "Isinya ikut terhapus bila aplikasi dicopot, dan PIN yang lupa tidak bisa dipulihkan.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
            Button(onClick = {
                val biometric = BiometricManager.from(ctx)
                    .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                    BiometricManager.BIOMETRIC_SUCCESS
                if (biometric) {
                    val prompt = BiometricPrompt(st.activity,
                        androidx.core.content.ContextCompat.getMainExecutor(ctx),
                        object : BiometricPrompt.AuthenticationCallback() {
                            override fun onAuthenticationSucceeded(
                                result: BiometricPrompt.AuthenticationResult) {
                                st.vaultUnlocked = true }
                            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                                if (code != BiometricPrompt.ERROR_USER_CANCELED)
                                    pinDialog = if (st.prefs.hasPin()) "masuk" else "buat" }
                        })
                    prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Buka Brankas")
                        .setNegativeButtonText(if (st.prefs.hasPin()) "Pakai PIN" else "Batal")
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                        .build())
                } else pinDialog = if (st.prefs.hasPin()) "masuk" else "buat"
            }, Modifier.fillMaxWidth().height(52.dp)) { Text("Buka brankas") }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${items.size} item · ${fmtSize(items.sumOf { it.size })}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = { pinDialog = "ganti" }) { Text("Ganti PIN") }
            }
            if (items.isEmpty()) EmptyState(Icons.Filled.Lock, "Brankas kosong",
                "Pilih foto/video di galeri, lalu ketuk Brankas untuk menyimpannya di sini.",
                Modifier.weight(1f))
            else LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f),
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                itemsIndexed(items, key = { _, it -> it.key() }) { index, item ->
                    Box {
                        MediaTile(st, item, onClick = { st.openViewer(items, index) },
                            onLongClick = { confirmDelete = item })
                        IconButton(onClick = { confirmDelete = item },
                            Modifier.align(Alignment.BottomEnd).size(36.dp)) {
                            Icon(Icons.Filled.MoreVert, "Opsi", tint = Color.White) }
                    }
                }
            }
        }
    }
    pinDialog?.let { mode ->
        PinDialog(mode, st,
            onDismiss = { pinDialog = null },
            onDone = { pinDialog = null; st.vaultUnlocked = true })
    }
    confirmDelete?.let { item ->
        var restore by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { confirmDelete = null },
            title = { Text(item.name, maxLines = 1) },
            text = { Text("Pulihkan ke galeri (album GaleriKu) atau hapus permanen dari brankas?") },
            confirmButton = { Button(onClick = {
                scope.launch { val ok = withContext(Dispatchers.IO) { Vault.restore(ctx, item) }
                    st.snackbar = Pair(if (ok) "Dipulihkan ke galeri" else "Gagal memulihkan", null)
                    confirmDelete = null; refresh() } }) { Text("Pulihkan") } },
            dismissButton = { Row {
                TextButton(onClick = { Vault.delete(item); confirmDelete = null; refresh() },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error)) { Text("Hapus permanen") }
                TextButton(onClick = { confirmDelete = null }) { Text("Batal") } } })
    }
}

@Composable
fun PinDialog(mode: String, st: AppState, onDismiss: () -> Unit, onDone: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val creating = mode == "buat" || mode == "ganti"
    AlertDialog(onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(when (mode) { "buat" -> "Buat PIN brankas"; "ganti" -> "Ganti PIN"
            else -> "Masukkan PIN" }) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (creating) "PIN 4–6 digit. PIN yang lupa tidak bisa dipulihkan."
                else "Masukkan PIN brankasmu.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            OutlinedTextField(pin, { pin = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("PIN") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth())
            if (creating) OutlinedTextField(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(6) },
                label = { Text("Ulangi PIN") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        } },
        confirmButton = { Button(onClick = {
            when {
                pin.length < 4 -> error = "PIN minimal 4 digit."
                creating && pin != pin2 -> error = "PIN tidak sama, coba lagi."
                creating -> { st.prefs.setPin(pin); onDone() }
                System.currentTimeMillis() < st.pinLockUntil ->
                    error = "Terlalu banyak PIN salah. Coba lagi sebentar lagi."
                st.prefs.checkPin(pin) -> { st.pinFails = 0; onDone() }
                else -> { st.pinFails++
                    if (st.pinFails >= 5) { st.pinLockUntil = System.currentTimeMillis() + 30_000
                        st.pinFails = 0
                        error = "PIN salah 5 kali. Terkunci 30 detik." }
                    else error = "PIN salah." }
            } }) { Text(if (creating) "Simpan PIN" else "Buka") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
}

// ---------------- Folder tersembunyi ----------------
@Composable
fun HiddenScreen(st: AppState) {
    val buckets = st.all.groupBy { it.bucket }.entries
        .sortedBy { it.key.lowercase() }
    if (buckets.isEmpty()) { EmptyState(Icons.Filled.VisibilityOff, "Belum ada folder",
        "Folder foto dan videomu akan muncul di sini."); return }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Folder yang disembunyikan tidak muncul di galeri, album, favorit, " +
            "pencarian, duplikat, dan kenangan. File-nya tidak diubah.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp)) }
        items(buckets, key = { it.key }) { (bucket, items) ->
            val hiddenNow = bucket in st.hidden
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (hiddenNow) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(bucket.ifEmpty { "Lainnya" }, fontWeight = FontWeight.SemiBold)
                        Text("${items.size} item · ${fmtSize(items.sumOf { it.size })}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp)
                    }
                    Switch(hiddenNow, { hide ->
                        val s = HashSet(st.hidden)
                        if (hide) s.add(bucket) else s.remove(bucket)
                        st.hidden = s; st.prefs.hiddenBuckets = s
                        st.snackbar = Pair(if (hide) "Folder disembunyikan" else "Folder ditampilkan", {
                            val s2 = HashSet(st.hidden)
                            if (hide) s2.remove(bucket) else s2.add(bucket)
                            st.hidden = s2; st.prefs.hiddenBuckets = s2 })
                    })
                }
            }
        }
    }
}

// ---------------- Daftar pilih (duplikat / file besar / sampah) ----------------
@Composable
fun PickList(st: AppState, groups: List<Pair<String, List<MediaItem>>>,
             selected: Set<String>, onToggle: (MediaItem) -> Unit,
             badge: (MediaItem) -> String?, emptyTitle: String, emptyBody: String) {
    val flat = groups.flatMap { it.second }
    if (flat.isEmpty()) { EmptyState(Icons.Filled.CheckCircle, emptyTitle, emptyBody); return }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { (label, items) ->
            if (label.isNotEmpty()) item {
                Text(label, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp)) }
            items(items, key = { it.key() }) { item ->
                val ctx = LocalContext.current
                val checked = item.key() in selected
                Surface(Modifier.fillMaxWidth().clickable { onToggle(item) },
                    RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)) {
                            AsyncImage(ImageRequest.Builder(ctx).data(item.uri).size(200)
                                .decoderFactory(VideoFrameDecoder.Factory()).build(),
                                item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            if (item.isVideo) Icon(Icons.Filled.PlayArrow, null,
                                Modifier.align(Alignment.Center).size(22.dp), Color.White)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text("${fmtSize(item.size)} · ${dateLabel(item.dateAdded)}" +
                                (badge(item)?.let { " · $it" } ?: ""),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                        Checkbox(checked, { onToggle(item) })
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingDelete(count: Int, label: String, onClick: () -> Unit) {
    AnimatedVisibility(count > 0, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
        ExtendedFloatingActionButton(onClick = onClick,
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = Color.White,
            icon = { Icon(Icons.Filled.Delete, null) },
            text = { Text(label, fontWeight = FontWeight.Bold) })
    }
}

@Composable
fun DuplicatesScreen(st: AppState, onDelete: (List<MediaItem>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var scanning by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var groups by remember { mutableStateOf<List<List<MediaItem>>>(emptyList()) }
    var scanned by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cancelled by remember { mutableStateOf(false) }
    var keepOldest by remember { mutableStateOf(false) }
    fun applyKeep(gs: List<List<MediaItem>>, oldest: Boolean): Set<String> =
        gs.flatMap { g -> if (oldest) g.dropLast(1) else g.drop(1) }.map { it.key() }.toSet()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (scanned) "${groups.size} grup kembar" else "Pindai file kembar",
                    Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (scanning) TextButton(onClick = { cancelled = true }) { Text("Batalkan") }
                else Button(onClick = {
                    scanning = true; cancelled = false; progress = 0f
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            val candidates = st.all.filter { it.bucket !in st.hidden && it.size > 0 }
                                .groupBy { it.size.toString() + if (it.isVideo) "v" else "p" }
                                .values.filter { it.size > 1 }.flatten()
                            val byHash = mutableMapOf<String, MutableList<MediaItem>>()
                            candidates.forEachIndexed { i, item ->
                                if (cancelled) return@withContext emptyList()
                                hashSample(ctx, item)?.let { h ->
                                    byHash.getOrPut(h) { mutableListOf() }.add(item) }
                                if (i % 10 == 0) withContext(Dispatchers.Main) {
                                    progress = if (candidates.isEmpty()) 1f
                                        else i.toFloat() / candidates.size }
                            }
                            byHash.values.filter { it.size > 1 }
                                .map { it.sortedByDescending { m -> m.dateAdded } }
                                .sortedByDescending { g -> g.first().size * (g.size - 1) }
                        }
                        groups = result; scanned = true; scanning = false
                        selected = applyKeep(result, keepOldest)
                    }
                }) { Icon(Icons.Filled.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Pindai") }
            }
            if (scanned && groups.isNotEmpty()) Row(
                Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !keepOldest, onClick = {
                    keepOldest = false; selected = applyKeep(groups, false) },
                    label = { Text("Simpan terbaru", maxLines = 1, softWrap = false) })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = keepOldest, onClick = {
                    keepOldest = true; selected = applyKeep(groups, true) },
                    label = { Text("Simpan terlama", maxLines = 1, softWrap = false) })
                Spacer(Modifier.weight(1f))
                TextButton(onClick = {
                    selected = if (selected.size == groups.flatten().size) emptySet()
                        else groups.flatten().map { it.key() }.toSet() }) {
                    Text(if (selected.size == groups.flatten().size) "Batalkan semua" else "Pilih semua", maxLines = 1, softWrap = false) }
            }
            if (scanning) Column(Modifier.padding(16.dp)) {
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Memindai… ${(progress * 100).toInt()}%",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            } else if (!scanned) EmptyState(Icons.Filled.ContentCopy, "Cari file kembar",
                "GaleriKu membandingkan ukuran dan sidik isi file. Salinan ekstra " +
                "otomatis tercentang, yang pertama disimpan.", Modifier.weight(1f))
            else PickList(st,
                groups.map { g -> "Kembar ${g.size} · ${fmtSize(g.first().size)}" to g },
                selected, { item ->
                    selected = if (item.key() in selected) selected - item.key()
                        else selected + item.key() },
                badge = { item -> if (groups.any { (if (keepOldest) it.last() else it.first()) == item }) "Simpan" else null },
                "Tidak ada duplikat", "Tidak ditemukan file kembar. Galerimu rapi!")
        }
        val chosen = groups.flatten().filter { it.key() in selected }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)) {
            FloatingDelete(chosen.size,
                "Hapus ${chosen.size} · hemat ${fmtSize(chosen.sumOf { it.size })}") {
                onDelete(chosen) }
        }
    }
}

@Composable
fun LargeFilesScreen(st: AppState, onDelete: (List<MediaItem>) -> Unit) {
    var thresholdMb by remember { mutableStateOf(10L) }
    val items = st.all.filter { it.bucket !in st.hidden && it.size >= thresholdMb * 1024 * 1024 }
        .sortedByDescending { it.size }.take(100)
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(10L, 50L, 100L).forEach { mb ->
                FilterChip(selected = thresholdMb == mb,
                    onClick = { thresholdMb = mb; selected = emptySet() },
                    label = { Text("≥ $mb MB", maxLines = 1, softWrap = false) })
                Spacer(Modifier.width(8.dp)) }
            Spacer(Modifier.weight(1f))
            if (items.isNotEmpty()) TextButton(onClick = {
                selected = if (selected.size == items.size) emptySet()
                    else items.map { it.key() }.toSet() }) {
                Text(if (selected.size == items.size) "Batalkan semua" else "Pilih semua", maxLines = 1, softWrap = false) }
        }
        Box(Modifier.weight(1f)) {
        PickList(st, listOf("" to items), selected, { item ->
            selected = if (item.key() in selected) selected - item.key() else selected + item.key() },
            badge = { it.bucket }, "Tidak ada file besar",
            "Tidak ada foto/video $thresholdMb MB ke atas di galerimu.")
        } }
        val chosen = items.filter { it.key() in selected }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)) {
            FloatingDelete(chosen.size,
                "Hapus ${chosen.size} · hemat ${fmtSize(chosen.sumOf { it.size })}") {
                onDelete(chosen) }
        }
    }
}

// ---------------- Kenangan ----------------
@Composable
fun MemoriesScreen(st: AppState) {
    val pool = st.all.filter { it.bucket !in st.hidden }
    val now = Calendar.getInstance()
    val onThisDay = pool.filter {
        val c = Calendar.getInstance().apply { timeInMillis = it.dateAdded * 1000 }
        c.get(Calendar.MONTH) == now.get(Calendar.MONTH) &&
            c.get(Calendar.DAY_OF_MONTH) == now.get(Calendar.DAY_OF_MONTH) &&
            c.get(Calendar.YEAR) < now.get(Calendar.YEAR)
    }
    var shuffleSeed by remember { mutableStateOf(System.nanoTime()) }
    val random = remember(shuffleSeed) { pool.shuffled(Random(shuffleSeed)).take(12) }
    val combined = (onThisDay + random.filter { r -> onThisDay.none { it.key() == r.key() } })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { shuffleSeed = System.nanoTime() }) {
                Icon(Icons.Filled.Shuffle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp)); Text("Acak lagi") }
        }
        if (combined.any { !it.isVideo }) Button(onClick = {
            st.slideStart = 0; st.slideshow = combined.filter { !it.isVideo } },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Icon(Icons.Filled.Slideshow, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp)); Text("Slideshow kenangan") }
        if (combined.isEmpty()) EmptyState(Icons.Filled.AutoAwesome, "Belum ada kenangan",
            "Kenangan dari tahun lalu dan pilihan acak akan muncul di sini.", Modifier.weight(1f))
        else LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f),
            contentPadding = PaddingValues(6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (onThisDay.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Hari ini di tahun lalu", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp)) }
                itemsIndexed(onThisDay, key = { _, it -> "d" + it.key() }) { _, item ->
                    MediaTile(st, item, onClick = {
                        st.openViewer(combined, combined.indexOf(item)) }, onLongClick = { }) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Acak untukmu", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp)) }
            itemsIndexed(random, key = { _, it -> "r" + it.key() }) { _, item ->
                MediaTile(st, item, onClick = {
                    st.openViewer(combined, combined.indexOf(item)) }, onLongClick = { }) }
        }
    }
}

// ---------------- Sampah ----------------
@Composable
fun TrashScreen(st: AppState, reload: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmPermanent by remember { mutableStateOf(false) }
    fun refresh() { scope.launch { items = withContext(Dispatchers.IO) { MediaRepo.loadTrash(ctx) }
        loading = false } }
    LaunchedEffect(Unit) { refresh() }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) {
        selected = emptySet(); refresh(); reload() }
    fun act(permanent: Boolean) {
        if (Build.VERSION.SDK_INT < 30) return
        val chosen = items.filter { it.key() in selected }
        try {
            val pi = if (permanent) android.provider.MediaStore.createDeleteRequest(
                    ctx.contentResolver, chosen.map { it.uri })
                else android.provider.MediaStore.createTrashRequest(
                    ctx.contentResolver, chosen.map { it.uri }, false)
            launcher.launch(androidx.activity.result.IntentSenderRequest
                .Builder(pi.intentSender).build())
        } catch (e: Exception) { toast(ctx, "Tidak bisa memproses sampah di HP ini") }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Item di sampah otomatis hilang permanen setelah 30 hari.",
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                if (items.isNotEmpty()) TextButton(onClick = {
                    selected = if (selected.size == items.size) emptySet()
                        else items.map { it.key() }.toSet() }) {
                    Text(if (selected.size == items.size) "Batalkan semua" else "Pilih semua", maxLines = 1, softWrap = false) }
            }
            if (loading) Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                CircularProgressIndicator() }
            else PickList(st, listOf("" to items), selected, { item ->
                selected = if (item.key() in selected) selected - item.key()
                    else selected + item.key() },
                badge = { item ->
                    val days = maxOf(0, (item.expires * 1000 - System.currentTimeMillis()) / 86_400_000)
                    "sisa $days hari" },
                "Sampah kosong", "Item yang kamu hapus akan singgah di sini dulu.")
        }
        AnimatedVisibility(selected.isNotEmpty(), Modifier.align(Alignment.BottomCenter)
            .padding(bottom = 20.dp), enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExtendedFloatingActionButton(onClick = { act(false) },
                    icon = { Icon(Icons.Filled.RestoreFromTrash, null) },
                    text = { Text("Pulihkan ${selected.size}", fontWeight = FontWeight.Bold) })
                ExtendedFloatingActionButton(onClick = { confirmPermanent = true },
                    containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White,
                    icon = { Icon(Icons.Filled.DeleteForever, null) },
                    text = { Text("Permanen", fontWeight = FontWeight.Bold) })
            }
        }
    }
    if (confirmPermanent) AlertDialog(onDismissRequest = { confirmPermanent = false },
        icon = { Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Hapus permanen?") },
        text = { Text("${selected.size} item akan hilang selamanya dan tidak bisa dipulihkan.") },
        confirmButton = { Button(onClick = { confirmPermanent = false; act(true) },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
            Text("Ya, hapus permanen") } },
        dismissButton = { TextButton(onClick = { confirmPermanent = false }) { Text("Batal") } })
}

// ---------------- Statistik ----------------
@Composable
fun StatsScreen(st: AppState) {
    val photos = st.all.filter { !it.isVideo }; val videos = st.all.filter { it.isVideo }
    val albums = st.all.groupBy { it.bucket.ifEmpty { "Lainnya" } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Foto", "${photos.size}", fmtSize(photos.sumOf { it.size }), Modifier.weight(1f))
            StatCard("Video", "${videos.size}", fmtSize(videos.sumOf { it.size }), Modifier.weight(1f))
        } }
        item { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Album", "${albums.size}", "folder", Modifier.weight(1f))
            StatCard("Favorit", "${st.favourites.size}", "item", Modifier.weight(1f))
        } }
        item { StatCard("Total penyimpanan galeri", fmtSize(st.all.sumOf { it.size }),
            "${st.all.size} item", Modifier.fillMaxWidth()) }
        item {
            val (free, total) = try {
                val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
                stat.availableBytes to stat.totalBytes
            } catch (e: Exception) { 0L to 0L }
            Column {
                StatCard("Ruang bebas di HP", fmtSize(free),
                    "dari total ${fmtSize(total)}", Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (total > 0) 1f - free.toFloat() / total else 0f },
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                        .clip(RoundedCornerShape(4.dp)))
            }
        }
        item { Text("Per tahun", style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
        val byYear = st.all.groupBy {
            java.util.Calendar.getInstance().apply { timeInMillis = it.dateAdded * 1000 }
                .get(java.util.Calendar.YEAR) }.entries.sortedByDescending { it.key }
        val maxYear = byYear.maxOfOrNull { it.value.size } ?: 1
        items(byYear, key = { it.key }) { (year, items) ->
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$year", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text("${items.size} item · ${fmtSize(items.sumOf { it.size })}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { items.size.toFloat() / maxYear },
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                            .clip(RoundedCornerShape(3.dp)))
                }
            }
        }
        item { Text("Album terbesar", style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
        items(albums.entries.sortedByDescending { e -> e.value.sumOf { it.size } }.take(8),
            key = { it.key }) { (name, items) ->
            Surface(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${items.size} item · ${fmtSize(items.sumOf { it.size })}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
@Composable
fun StatCard(label: String, value: String, sub: String, modifier: Modifier) {
    Surface(modifier, RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(20.dp)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}
