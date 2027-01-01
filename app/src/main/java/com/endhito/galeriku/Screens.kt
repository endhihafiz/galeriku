package com.endhito.galeriku

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.abs

@Composable
fun MainScaffold(st: AppState, reload: () -> Unit, onDeleteSelected: (List<MediaItem>) -> Unit) {
    val ctx = LocalContext.current
    androidx.activity.compose.BackHandler(st.sub != null || st.albumFilter != null ||
        st.selection.isNotEmpty() || st.query.isNotEmpty()) {
        when {
            st.selection.isNotEmpty() -> st.selection = emptySet()
            st.query.isNotEmpty() -> st.query = ""
            st.sub != null -> { st.sub = null; st.vaultUnlocked = false }
            st.albumFilter != null -> st.albumFilter = null
        }
    }
    Scaffold(
        bottomBar = {
            if (st.sub == null) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(selected = st.tab == tab && st.albumFilter == null,
                        onClick = { st.tab = tab; st.albumFilter = null; st.selection = emptySet() },
                        icon = { Icon(if (st.tab == tab && st.albumFilter == null) tab.iconSelected else tab.icon, tab.label, Modifier.size(24.dp)) }, label = { Text(tab.label) })
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                st.sub != null -> SubScreen(st, reload, onDeleteSelected)
                st.albumFilter != null -> Column {
                    TopBar(st.albumFilter!!, onBack = { st.albumFilter = null })
                    MediaGrid(st, st.visible(), Modifier.weight(1f))
                }
                st.tab == Tab.Album -> AlbumScreen(st)
                st.tab == Tab.Lainnya -> LainnyaScreen(st)
                else -> GalleryScreen(st, reload)
            }
            // Bar aksi melayang mode pilih
            AnimatedVisibility(st.selection.isNotEmpty() && st.sub == null,
                Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                SelectionBar(st, onDeleteSelected)
            }
        }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).padding(start = if (onBack == null) 12.dp else 0.dp),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun GalleryScreen(st: AppState, reload: () -> Unit) {
    var sortMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(if (st.tab == Tab.Favorit) "Favorit" else "Galeri") {
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.Filled.Sort, "Urutkan") }
                DropdownMenu(sortMenu, { sortMenu = false }) {
                    listOf("Terbaru dulu", "Terlama dulu", "Nama A–Z", "Ukuran terbesar")
                        .forEachIndexed { i, label ->
                            DropdownMenuItem(text = { Text(label) },
                                leadingIcon = { if (st.sortMode == i) Icon(Icons.Filled.Check, null) },
                                onClick = { st.sortMode = i; st.prefs.sort = i; sortMenu = false })
                        }
                }
            }
            Box(Modifier.size(40.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                Text("E", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(8.dp))
        }
        OutlinedTextField(st.query, { st.query = it }, Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp), placeholder = { Text("Cari foto, video, album...") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (st.query.isNotEmpty()) IconButton(onClick = { st.query = "" }) {
                Icon(Icons.Filled.Close, "Hapus pencarian") } },
            singleLine = true, shape = RoundedCornerShape(28.dp))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val chips: List<Pair<String, ImageVector?>> = listOf("Semua" to null, "Foto" to Icons.Filled.Image,
                "Video" to Icons.Filled.Videocam, "Favorit" to Icons.Filled.Favorite)
            chips.forEachIndexed { i, (label, icon) ->
                FilterChip(selected = st.filter == i, onClick = { st.filter = i },
                    label = { Text(label) },
                    leadingIcon = icon?.let { { Icon(it, null, Modifier.size(18.dp)) } })
            }
        }
        Spacer(Modifier.height(8.dp))
        if (st.loading) Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            CircularProgressIndicator() }
        else MediaGrid(st, st.visible(), Modifier.weight(1f), onRefresh = reload)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGrid(st: AppState, items: List<MediaItem>, modifier: Modifier = Modifier,
              onRefresh: (() -> Unit)? = null, grouped: Boolean = true,
              onItemClick: ((List<MediaItem>, Int) -> Unit)? = null) {
    if (items.isEmpty()) {
        EmptyState(Icons.Filled.PhotoLibrary, "Tidak ada media",
            "Foto dan video yang cocok akan muncul di sini.", modifier)
        return
    }
    val groups: List<Pair<String, List<MediaItem>>> = if (grouped) items.groupBy { dateLabel(it.dateAdded) }.entries.map { it.key to it.value }
        else listOf("" to items)
    var pinchAccum by remember { mutableStateOf(1f) }
    LazyVerticalGrid(GridCells.Fixed(st.columns), modifier
        .pointerInput(Unit) {
            detectTransformGestures { _, _, zoom, _ ->
                pinchAccum *= zoom
                if (pinchAccum > 1.25f && st.columns > 2) {
                    st.columns--; st.prefs.columns = st.columns; pinchAccum = 1f }
                if (pinchAccum < 0.8f && st.columns < 5) {
                    st.columns++; st.prefs.columns = st.columns; pinchAccum = 1f }
            }
        },
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        groups.forEach { (label, group) ->
            if (label.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(label, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 6.dp))
            }
            itemsIndexed(group, key = { _, it -> it.key() }) { index, item ->
                val globalIndex = items.indexOf(item)
                MediaTile(st, item,
                    onClick = {
                        if (st.selection.isNotEmpty()) toggleSelect(st, item)
                        else if (onItemClick != null) onItemClick(items, globalIndex)
                        else st.openViewer(items, globalIndex)
                    },
                    onLongClick = { toggleSelect(st, item) })
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(72.dp)) }
    }
}

fun toggleSelect(st: AppState, item: MediaItem) {
    val s = st.selection.toMutableSet()
    if (!s.remove(item.key())) s.add(item.key())
    st.selection = s
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaTile(st: AppState, item: MediaItem, onClick: () -> Unit, onLongClick: () -> Unit) {
    val ctx = LocalContext.current
    val selected = item.key() in st.selection
    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(if (st.columns <= 3) 12.dp else 8.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(item.uri).size(400)
                .decoderFactory(VideoFrameDecoder.Factory()).crossfade(true).build(),
            contentDescription = item.name, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize())
        if (item.isVideo) Row(Modifier.align(Alignment.BottomEnd).padding(4.dp)
            .clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 5.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(12.dp), Color.White)
            Text(fmtDuration(item.duration), color = Color.White, fontSize = 11.sp)
        }
        if (item.key() in st.favourites) Icon(Icons.Filled.Favorite, "Favorit",
            Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp), Color(0xFFF43F5E))
        if (selected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
            Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                Icon(Icons.Filled.Check, "Terpilih", Modifier.size(16.dp),
                    MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(icon, null, Modifier.size(64.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SelectionBar(st: AppState, onDelete: (List<MediaItem>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val selectedItems = st.all.filter { it.key() in st.selection }
    Surface(Modifier.fillMaxWidth().padding(12.dp), RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
        Column(Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { st.selection = emptySet() }) { Icon(Icons.Filled.Close, "Batal") }
                Text("${st.selection.size} dipilih", fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { st.selection = st.visible().map { it.key() }.toSet() }) {
                    Text("Pilih semua") }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                ActionCell(Icons.Filled.Share, "Bagikan") { shareItems(ctx, selectedItems) }
                ActionCell(Icons.Filled.Favorite, "Favorit") {
                    selectedItems.forEach { st.toggleFav(it) }; st.selection = emptySet() }
                ActionCell(Icons.Filled.Lock, "Brankas") {
                    scope.launch { val ok = withContext(Dispatchers.IO) { Vault.copyIn(ctx, selectedItems) }
                        st.snackbar = Pair("${ok.size} item disalin ke brankas", null)
                        st.selection = emptySet() } }
                ActionCell(Icons.Filled.Delete, "Hapus", MaterialTheme.colorScheme.error) {
                    onDelete(selectedItems) }
            }
        }
    }
}

@Composable
fun RowScope.ActionCell(icon: ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onClick() }
        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = tint ?: MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 12.sp, color = tint ?: MaterialTheme.colorScheme.onSurface)
    }
}

fun shareItems(ctx: android.content.Context, items: List<MediaItem>) {
    if (items.isEmpty()) return
    fun shareUri(item: MediaItem) = if (item.inVault) VaultProvider.uriFor(File(item.vaultPath)) else item.uri
    val intent = if (items.size == 1) Intent(Intent.ACTION_SEND).apply {
        type = items[0].mime.ifEmpty { "*/*" }
        putExtra(Intent.EXTRA_STREAM, shareUri(items[0]))
    } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { shareUri(it) }))
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(intent, "Bagikan"))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumScreen(st: AppState) {
    val albums = st.all.filter { it.bucket !in st.hidden }
        .groupBy { it.bucket.ifEmpty { "Lainnya" } }
        .entries.sortedByDescending { it.value.size }
    Column(Modifier.fillMaxSize()) {
        TopBar("Album")
        if (albums.isEmpty()) EmptyState(Icons.Filled.Collections, "Belum ada album",
            "Album dari folder foto dan videomu akan muncul di sini.", Modifier.weight(1f))
        else LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items(albums, key = { it.key }) { (name, items) ->
                val ctx = LocalContext.current
                Column(Modifier.combinedClickable(
                    onClick = { st.albumFilter = name },
                    onLongClick = {
                        val raw = items.first().bucket
                        val s = HashSet(st.hidden); s.add(raw); st.hidden = s; st.prefs.hiddenBuckets = s
                        st.snackbar = Pair("Album $name disembunyikan", {
                            val s2 = HashSet(st.hidden); s2.remove(raw)
                            st.hidden = s2; st.prefs.hiddenBuckets = s2 })
                    })) {
                    Box(Modifier.aspectRatio(1.2f).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)) {
                        AsyncImage(ImageRequest.Builder(ctx).data(items.first().uri).size(500)
                            .decoderFactory(VideoFrameDecoder.Factory()).crossfade(true).build(),
                            name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text("${items.size} item", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun LainnyaScreen(st: AppState) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { TopBar("Lainnya") }
        item {
            SectionLabel("Tampilan")
            val options = listOf("sistem" to ("Sistem" to Icons.Filled.PhoneAndroid),
                "terang" to ("Terang" to Icons.Filled.LightMode),
                "gelap" to ("Gelap" to Icons.Filled.DarkMode))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                options.forEachIndexed { i, (key, pair) ->
                    SegmentedButton(selected = st.themeMode == key,
                        onClick = { st.themeMode = key; st.prefs.theme = key },
                        shape = SegmentedButtonDefaults.itemShape(i, options.size),
                        icon = { Icon(pair.second, null, Modifier.size(18.dp)) }) { Text(pair.first) }
                }
            }
            Text("Sistem mengikuti mode terang/gelap HP.",
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        item {
            SectionLabel("Grid")
            Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Kolom grid", Modifier.weight(1f), fontSize = 16.sp)
                    StepperButton(Icons.Filled.Remove, st.columns > 2) {
                        st.columns--; st.prefs.columns = st.columns }
                    Text("${st.columns}", Modifier.width(40.dp), fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    StepperButton(Icons.Filled.Add, st.columns < 5) {
                        st.columns++; st.prefs.columns = st.columns }
                }
            }
            Text("Bisa juga cubit (pinch) langsung di grid.",
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        item { SectionLabel("Fitur") }
        val features = listOf(
            Triple(Icons.Filled.Lock, "Brankas", "Foto & video privat, dibuka sidik jari / PIN") to Sub.Brankas,
            Triple(Icons.Filled.VisibilityOff, "Folder tersembunyi", "Sembunyikan folder dari galeri") to Sub.Tersembunyi,
            Triple(Icons.Filled.ContentCopy, "Duplikat", "Cari file kembar, hemat penyimpanan") to Sub.Duplikat,
            Triple(Icons.Filled.Storage, "File besar", "Video & foto paling besar di HP") to Sub.FileBesar,
            Triple(Icons.Filled.AutoAwesome, "Kenangan", "Hari ini di tahun lalu & acak untukmu") to Sub.Kenangan,
            Triple(Icons.Filled.Delete, "Sampah", "Item terhapus, pulihkan dalam 30 hari") to Sub.Sampah,
            Triple(Icons.Filled.BarChart, "Statistik", "Ringkasan penyimpanan galerimu") to Sub.Statistik)
        items(features) { (triple, sub) ->
            FeatureCard(triple.first, triple.second, triple.third) { st.sub = sub }
        }
        item {
            SectionLabel("Pengaturan")
            var permDefault by remember { mutableStateOf(st.prefs.deletePermanentDefault) }
            Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp), RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hapus permanen sebagai bawaan", fontWeight = FontWeight.SemiBold)
                        Text("Tombol hapus langsung ke konfirmasi permanen, tanpa pilihan sampah.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    Switch(permDefault, { permDefault = it; st.prefs.deletePermanentDefault = it })
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("GaleriKu v2.0 · Kotlin + Compose · tanpa internet",
                Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text, Modifier.padding(start = 20.dp, top = 20.dp, bottom = 10.dp),
        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable
fun StepperButton(icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, enabled = enabled, modifier = Modifier.size(40.dp)) {
        Icon(icon, null, Modifier.size(20.dp)) }
}
@Composable
fun FeatureCard(icon: ImageVector, title: String, body: String, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp)
        .clickable { onClick() }, RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), MaterialTheme.colorScheme.primary) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
