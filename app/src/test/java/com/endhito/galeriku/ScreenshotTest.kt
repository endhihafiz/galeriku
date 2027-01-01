package com.endhito.galeriku

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import org.junit.Rule
import org.junit.Test

class ScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private fun fakeState(): AppState {
        val activity = MainActivity()
        activity.prefs = Prefs(paparazzi.context)
        val st = AppState(activity)
        val now = System.currentTimeMillis() / 1000
        st.all = (1..24).map { i ->
            MediaItem(i.toLong(), Uri.parse("content://media/external/images/media/$i"),
                "IMG_$i.jpg", if (i % 5 == 0) "video/mp4" else "image/jpeg",
                i % 5 == 0, now - i * 3600, 2_000_000L * i, 3000, 4000,
                if (i % 5 == 0) 18_000 else 0, if (i % 3 == 0) "WhatsApp Images" else "Camera",
                "DCIM/Camera")
        }
        st.loading = false
        return st
    }
    private fun shot(name: String, dark: Boolean, content: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(
            nightMode = if (dark) NightMode.NIGHT else NightMode.NOTNIGHT))
        paparazzi.snapshot(name) {
            GaleriKuTheme(if (dark) "gelap" else "terang") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    content() }
            }
        }
    }
    @Test fun galeriTerang() { val st = fakeState(); shot("galeri-terang", false) {
        MainScaffold(st, {}, {}) } }
    @Test fun galeriGelap() { val st = fakeState(); shot("galeri-gelap", true) {
        MainScaffold(st, {}, {}) } }
    @Test fun lainnyaTerang() { val st = fakeState(); st.tab = Tab.Lainnya
        shot("lainnya-terang", false) { MainScaffold(st, {}, {}) } }
    @Test fun lainnyaGelap() { val st = fakeState(); st.tab = Tab.Lainnya
        shot("lainnya-gelap", true) { MainScaffold(st, {}, {}) } }
    @Test fun albumGelap() { val st = fakeState(); st.tab = Tab.Album
        shot("album-gelap", true) { MainScaffold(st, {}, {}) } }
    @Test fun dialogHapusGelap() { val st = fakeState()
        shot("dialog-hapus-gelap", true) {
            DeleteDialog(st, st.all.take(3), {}, {}, {}) } }
    @Test fun dialogSambutanTerang() {
        shot("dialog-sambutan-terang", false) { WelcomeDialog {} } }
    @Test fun galeriSempitFontBesar() {
        // 360dp + font 1,3x: chip Favorit tidak boleh membungkus vertikal.
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(
            screenWidth = 990, nightMode = NightMode.NIGHT, fontScale = 1.3f))
        val st = fakeState()
        paparazzi.snapshot("galeri-sempit-font-besar") {
            GaleriKuTheme("gelap") {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainScaffold(st, {}, {}) } } }
    }
    @Test fun semuaSubLayar() {
        for ((sub, name) in listOf(Sub.Brankas to "brankas", Sub.Tersembunyi to "tersembunyi",
                Sub.Duplikat to "duplikat", Sub.FileBesar to "file-besar",
                Sub.Kenangan to "kenangan", Sub.Sampah to "sampah",
                Sub.Statistik to "statistik")) {
            val st = fakeState(); st.sub = sub
            shot("$name-terang", false) { MainScaffold(st, {}, {}) }
            val st2 = fakeState(); st2.sub = sub
            shot("$name-gelap", true) { MainScaffold(st2, {}, {}) }
        }
    }
    @Test fun albumTerangFavoritGelap() {
        val st = fakeState(); st.tab = Tab.Album
        shot("album-terang", false) { MainScaffold(st, {}, {}) }
        val st2 = fakeState(); st2.tab = Tab.Favorit
        st2.favourites = st2.all.take(6).map { it.key() }.toMutableSet()
        shot("favorit-gelap", true) { MainScaffold(st2, {}, {}) }
    }
    @Test fun dialogPinDanIzin() {
        val st = fakeState()
        shot("dialog-pin-gelap", true) { PinDialog("masuk", st, {}, {}) }
        shot("izin-terang", false) { PermissionScreen {} }
        shot("izin-gelap", true) { PermissionScreen {} }
    }
    @Test fun navigasiBawah() {
        shot("navigasi-terang", false) { NavPreview() }
        shot("navigasi-gelap", true) { NavPreview() }
    }
    @Composable fun NavPreview() {
        Column(Modifier.fillMaxSize(), Arrangement.Bottom) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Tab.entries.forEachIndexed { i, tab ->
                    NavigationBarItem(selected = i == 0, onClick = {},
                        icon = { Icon(if (i == 0) tab.iconSelected else tab.icon,
                            tab.label, Modifier.size(24.dp)) },
                        label = { Text(tab.label) })
                }
            }
        }
    }
}
