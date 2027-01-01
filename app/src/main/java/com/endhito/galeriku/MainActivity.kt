package com.endhito.galeriku

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.decode.VideoFrameDecoder
import kotlinx.coroutines.*
import java.io.File
import java.util.Calendar
import kotlin.math.abs

class MainActivity : androidx.fragment.app.FragmentActivity() {
    lateinit var prefs: Prefs
    var inPip by mutableStateOf(false)
    var pendingViewUri by mutableStateOf<Uri?>(null)
    var appState: AppState? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        if (intent?.action == Intent.ACTION_VIEW) pendingViewUri = intent.data
        setContent { AppRoot(this) }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) pendingViewUri = intent.data
    }
    override fun onStop() {
        super.onStop()
        // Brankas terkunci lagi saat aplikasi ditinggal (kecuali PiP).
        if (!inPip) appState?.vaultUnlocked = false
    }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        inPip = isInPictureInPictureMode
    }
    fun enterPip(width: Int = 16, height: Int = 9) {
        if (Build.VERSION.SDK_INT >= 26) {
            val w = width.coerceIn(1, 10000); val h = height.coerceIn(1, 10000)
            val ratio = Rational(w, h)
            val safe = if (ratio.toFloat() in 0.42f..2.39f) ratio else Rational(16, 9)
            try { enterPictureInPictureMode(PictureInPictureParams.Builder()
                .setAspectRatio(safe).build()) } catch (e: Exception) { }
        }
    }
}

enum class Tab(val label: String, val icon: ImageVector, val iconSelected: ImageVector) {
    Galeri("Galeri", Icons.Outlined.PhotoLibrary, Icons.Filled.PhotoLibrary),
    Album("Album", Icons.Outlined.Collections, Icons.Filled.Collections),
    Favorit("Favorit", Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    Lainnya("Lainnya", Icons.Outlined.MoreHoriz, Icons.Filled.MoreHoriz)
}
enum class Sub { Brankas, Tersembunyi, Duplikat, FileBesar, Kenangan, Sampah, Statistik }

class AppState(val activity: MainActivity) {
    val prefs get() = activity.prefs
    var themeMode by mutableStateOf(prefs.theme)
    var tab by mutableStateOf(Tab.Galeri)
    var sub by mutableStateOf<Sub?>(null)
    var albumFilter by mutableStateOf<String?>(null)
    var all by mutableStateOf<List<MediaItem>>(emptyList())
    var loading by mutableStateOf(true)
    var query by mutableStateOf("")
    var filter by mutableStateOf(0) // 0 semua 1 foto 2 video 3 favorit
    var sortMode by mutableStateOf(prefs.sort)
    var columns by mutableStateOf(prefs.columns)
    var favourites by mutableStateOf(prefs.favourites)
    var hidden by mutableStateOf(prefs.hiddenBuckets)
    var selection by mutableStateOf<Set<String>>(emptySet())
    var viewerList by mutableStateOf<List<MediaItem>>(emptyList())
    var viewerIndex by mutableStateOf(-1)
    var slideshow by mutableStateOf<List<MediaItem>>(emptyList())
    var slideStart by mutableStateOf(0)
    var editorItem by mutableStateOf<MediaItem?>(null)
    var vaultUnlocked by mutableStateOf(false)
    var snackbar by mutableStateOf<Pair<String, (() -> Unit)?>?>(null)
    var deleteRequest by mutableStateOf<List<MediaItem>?>(null)
    var welcome by mutableStateOf(false)
    var limitedAccess by mutableStateOf(false)
    var pinFails by mutableStateOf(0)
    var pinLockUntil by mutableStateOf(0L)

    fun visible(): List<MediaItem> {
        var list = all.filter { albumFilter != null || it.bucket !in hidden }
        albumFilter?.let { a -> list = list.filter { (it.bucket.ifEmpty { "Lainnya" }) == a } }
        if (tab == Tab.Favorit) list = list.filter { it.key() in favourites }
        when (filter) {
            1 -> list = list.filter { !it.isVideo }; 2 -> list = list.filter { it.isVideo }
            3 -> list = list.filter { it.key() in favourites }
        }
        if (query.isNotBlank()) {
            val q = query.lowercase()
            val monthFmt = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale("id", "ID"))
            list = list.filter {
                (it.name + " " + it.bucket + " " + it.path + " " +
                    monthFmt.format(java.util.Date(it.dateAdded * 1000)) + " " +
                    dateLabel(it.dateAdded)).lowercase().contains(q) }
        }
        return when (sortMode) {
            1 -> list.sortedBy { it.dateAdded }; 2 -> list.sortedBy { it.name.lowercase() }
            3 -> list.sortedByDescending { it.size }; else -> list.sortedByDescending { it.dateAdded }
        }
    }
    fun toggleFav(item: MediaItem) {
        val s = HashSet(favourites)
        if (!s.remove(item.key())) s.add(item.key())
        favourites = s; prefs.favourites = s
    }
    fun openViewer(list: List<MediaItem>, index: Int) { viewerList = list; viewerIndex = index }
}

@Composable
fun AppRoot(activity: MainActivity) {
    val st = remember { AppState(activity) }
    activity.appState = st
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var hasPerm by remember { mutableStateOf(hasMediaPermission(activity)) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { hasPerm = hasMediaPermission(activity) }
    fun reload() {
        st.loading = true
        scope.launch { val items = withContext(Dispatchers.IO) { MediaRepo.load(ctx) }
            st.all = items; st.loading = false
            if (!st.prefs.onboarded) { st.prefs.onboarded = true; st.welcome = true } }
    }
    LaunchedEffect(hasPerm) {
        st.limitedAccess = hasPerm && Build.VERSION.SDK_INT >= 34 &&
            neededPermissions().none { ContextCompat.checkSelfPermission(activity, it) ==
                PackageManager.PERMISSION_GRANTED }
        if (hasPerm) reload() }
    // Dibuka dari aplikasi File (intent VIEW): langsung tampilkan medianya.
    LaunchedEffect(activity.pendingViewUri) {
        activity.pendingViewUri?.let { uri ->
            val item = withContext(Dispatchers.IO) { MediaRepo.itemFromUri(ctx, uri) }
            st.openViewer(listOf(item), 0)
            activity.pendingViewUri = null
        }
    }

    // Hapus: trash / permanen lewat IntentSender sistem
    var pendingTrash by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var pendingKind by remember { mutableStateOf("") }
    var senderLauncherRef: androidx.activity.result.ActivityResultLauncher<IntentSenderRequest>? = null
    val senderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            when (pendingKind) {
                "trash" -> { val trashed = pendingTrash; reload()
                    st.snackbar = Pair("${trashed.size} item dipindah ke sampah", {
                        if (Build.VERSION.SDK_INT >= 30) try {
                            val pi = MediaStore.createTrashRequest(ctx.contentResolver,
                                trashed.map { it.uri }, false)
                            pendingKind = "restore"
                            senderLauncherRef?.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        } catch (e: Exception) { toast(ctx, "Tidak bisa mengurungkan di HP ini") }
                    }) }
                "restore" -> { st.snackbar = Pair("Dipulihkan dari sampah", null); reload() }
                "delete" -> { st.snackbar = Pair("Dihapus permanen", null); st.selection = emptySet(); reload() }
            }
        }
        pendingTrash = emptyList()
    }
    senderLauncherRef = senderLauncher
    fun trashNow(items: List<MediaItem>) {
        val real = items.filter { !it.inVault }
        items.filter { it.inVault }.forEach { Vault.delete(it) }
        if (real.isEmpty()) { reload(); return }
        if (Build.VERSION.SDK_INT >= 30) try {
            pendingTrash = real; pendingKind = "trash"
            val pi = MediaStore.createTrashRequest(ctx.contentResolver, real.map { it.uri }, true)
            senderLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()); return
        } catch (e: Exception) { }
        permanentNow(items, ctx, st, ::reload) { uris ->
            pendingKind = "delete"
            senderLauncher.launch(IntentSenderRequest.Builder(uris).build()) }
    }
    fun permanentNow2(items: List<MediaItem>) {
        val real = items.filter { !it.inVault }
        items.filter { it.inVault }.forEach { Vault.delete(it) }
        if (real.isEmpty()) { reload(); return }
        permanentNow(real, ctx, st, ::reload) { sender ->
            pendingKind = "delete"
            senderLauncher.launch(IntentSenderRequest.Builder(sender).build()) }
    }

    GaleriKuTheme(st.themeMode) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize()) {
                when {
                    !hasPerm -> PermissionScreen { permLauncher.launch(neededPermissions()) }
                    st.slideshow.isNotEmpty() -> SlideshowScreen(st) { st.slideshow = emptyList() }
                    st.editorItem != null -> EditorScreen(st, st.editorItem!!) { st.editorItem = null; reload() }
                    st.viewerIndex >= 0 -> ViewerScreen(st,
                        onClose = { st.viewerIndex = -1 },
                        onDelete = { st.deleteRequest = listOf(it) },
                        onTrash = { items -> trashNow(items); st.viewerIndex = -1 })
                    else -> MainScaffold(st, ::reload,
                        onDeleteSelected = { items -> st.deleteRequest = items },
                        onTrashSelected = { items -> trashNow(items) })
                }
                // Snackbar melayang
                st.snackbar?.let { (msg, action) ->
                    LaunchedEffect(msg) { delay(4000); if (st.snackbar?.first == msg) st.snackbar = null }
                    Snackbar(Modifier.align(Alignment.BottomCenter).padding(16.dp, 16.dp, 16.dp, 88.dp),
                        action = if (action != null) ({ TextButton(onClick = { action(); st.snackbar = null }) {
                            Text("Urungkan") } }) else null) { Text(msg) }
                }
                if (st.welcome) WelcomeDialog { st.welcome = false }
                st.deleteRequest?.let { items ->
                    DeleteDialog(st, items,
                        onDismiss = { st.deleteRequest = null },
                        onTrash = { st.deleteRequest = null; trashNow(items); st.selection = emptySet()
                            if (st.viewerIndex >= 0) st.viewerIndex = -1 },
                        onPermanent = { st.deleteRequest = null; permanentNow2(items); st.selection = emptySet()
                            if (st.viewerIndex >= 0) st.viewerIndex = -1 })
                }
            }
        }
    }
}

fun permanentNow(items: List<MediaItem>, ctx: android.content.Context, st: AppState,
                 reload: () -> Unit, launch: (android.content.IntentSender) -> Unit) {
    if (Build.VERSION.SDK_INT >= 30) try {
        val pi = MediaStore.createDeleteRequest(ctx.contentResolver, items.map { it.uri })
        launch(pi.intentSender); return
    } catch (e: Exception) { }
    var ok = 0
    items.forEach { try { ok += ctx.contentResolver.delete(it.uri, null, null) } catch (e: Exception) { } }
    toast(ctx, "$ok item dihapus permanen"); reload()
}
fun toast(ctx: android.content.Context, msg: String) =
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
fun neededPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
fun hasMediaPermission(ctx: android.content.Context): Boolean {
    if (neededPermissions().any { ContextCompat.checkSelfPermission(ctx, it) ==
            PackageManager.PERMISSION_GRANTED }) return true
    return Build.VERSION.SDK_INT >= 34 && ContextCompat.checkSelfPermission(ctx,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
}

@Composable
fun PermissionScreen(onAsk: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(72.dp), MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(20.dp))
        Text("GaleriKu butuh izin", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Izinkan akses foto dan video supaya galerimu bisa ditampilkan. " +
            "Semua tetap di HP ini, GaleriKu tidak punya akses internet.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onAsk, Modifier.fillMaxWidth().height(52.dp)) { Text("Izinkan akses") }
    }
}

@Composable
fun WelcomeDialog(onDone: () -> Unit) {
    AlertDialog(onDismissRequest = onDone,
        icon = { Icon(Icons.Filled.PhotoLibrary, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Selamat datang di GaleriKu") },
        text = { Text("• Ketuk foto/video untuk membuka, geser kanan-kiri untuk berpindah.\n" +
            "• Cubit atau ketuk dua kali untuk zoom.\n" +
            "• Tahan foto untuk memilih banyak.\n" +
            "• Cubit grid untuk mengubah jumlah kolom.\n" +
            "• Video diputar langsung di sini, ketuk dua kali sisi untuk maju/mundur 10 detik.") },
        confirmButton = { Button(onClick = onDone) { Text("Mulai") } })
}

@Composable
fun DeleteDialog(st: AppState, items: List<MediaItem>, onDismiss: () -> Unit,
                 onTrash: () -> Unit, onPermanent: () -> Unit) {
    val vaultOnly = items.all { it.inVault }
    var confirmPermanent by remember { mutableStateOf(st.prefs.deletePermanentDefault || vaultOnly) }
    if (!confirmPermanent) {
        AlertDialog(onDismissRequest = onDismiss,
            icon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Hapus ${items.size} item?") },
            text = { Text("Pindah ke sampah bisa dipulihkan selama 30 hari. " +
                "Hapus permanen langsung hilang dan tidak bisa diurungkan.") },
            confirmButton = { Button(onClick = onTrash) { Text("Ke sampah") } },
            dismissButton = { Row {
                TextButton(onClick = { confirmPermanent = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text("Hapus permanen") }
                TextButton(onClick = onDismiss) { Text("Batal") } } })
    } else {
        AlertDialog(onDismissRequest = onDismiss,
            icon = { Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Hapus permanen?") },
            text = { Text(if (vaultOnly) "${items.size} item akan dihapus permanen dari brankas dan tidak bisa dipulihkan."
                else "${items.size} item akan hilang selamanya dan tidak bisa dipulihkan.") },
            confirmButton = { Button(onClick = onPermanent,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Text("Ya, hapus permanen") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } })
    }
}
