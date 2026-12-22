package id.my.sandymind.skinplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.skin.Skin
import id.my.sandymind.skinplayer.sync.SyncManager

/** Skins, the library folder, the classic look and About. */
@Composable
fun SettingsScreen(
    skin: Skin,
    tracks: List<Track>,
    folder: String,
    onFolder: (String) -> Unit,
    classic: Boolean,
    onClassic: (Boolean) -> Unit,
    onSkins: () -> Unit,
    onAbout: () -> Unit,
    onSync: () -> Unit,
    onBackup: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var picking by remember { mutableStateOf(false) }
    val folders = remember(tracks) {
        tracks.groupBy { it.folder }.toList().sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.first })
    }
    SkinBackground(skin) {
        Column(Modifier.screenFrame(skin)) {
            TitleBar(skin, tr("Settings", "Setelan"), null)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingLine(skin, Icons.Rounded.Palette, "Skin", tr("Look and equalizer style", "Tampilan dan gaya equalizer"), onClick = onSkins)
                SettingLine(skin, Icons.Rounded.Folder, tr("Library folder", "Folder pustaka"),
                    folder.trimEnd('/') + tr(" · Home and the library read only this folder", " · Beranda dan pustaka hanya membaca folder ini")) { picking = true }
                SettingLine(skin, Icons.Rounded.Sync, tr("PC sync", "Sync PC"),
                    SyncManager.pc?.let { tr("Paired with ${it.name}", "Terhubung dengan ${it.name}") }
                        ?: tr("Copy songs from a PC folder with MediaTools", "Salin lagu dari folder di PC lewat MediaTools"), onClick = onSync)
                SettingLine(skin, Icons.Rounded.Dashboard, tr("Classic look", "Tampilan klasik"),
                    if (classic) tr("On: player with the 3×3 keypad", "Aktif: player dengan 9 tombol")
                    else tr("Off: Home, Play and Library at the bottom", "Mati: Beranda, Putar, dan Pustaka di bawah"), lit = classic) { onClassic(!classic) }
                SettingLine(skin, Icons.Rounded.Save, tr("Back up & restore", "Cadangkan & pulihkan"),
                    tr("Playlists, favorites, play counts, settings", "Playlist, favorit, hitungan putar, setelan"), onClick = onBackup)
                SettingLine(skin, Icons.Rounded.Info, tr("About", "Tentang"), tr("Version, language, support", "Versi, bahasa, dukungan"), onClick = onAbout)
            }
            BottomBar(skin, onBack)
        }
    }
    if (picking) SkinDialog(skin, tr("Library folder", "Folder pustaka"), { picking = false }) {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            val mt = Track.MEDIATOOLS_FOLDER + "/"
            if (folders.none { it.first.equals(mt, true) }) MenuLine(skin, "MediaTools", { onFolder(mt); picking = false }, sub = mt.trimEnd('/'))
            folders.forEach { (f, songs) ->
                MenuLine(skin, folderLabel(f), { onFolder(f); picking = false }, sub = f.trimEnd('/') + " · " + tr("${songs.size} songs", "${songs.size} lagu"))
            }
        }
    }
}

@Composable
fun SettingLine(skin: Skin, icon: ImageVector, title: String, sub: String, lit: Boolean = false, onClick: () -> Unit) {
    SkinKey(skin, onClick, Modifier.fillMaxWidth().heightIn(min = 64.dp), lit = lit) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (lit) skin.keyLit else skin.keyText, modifier = Modifier.size(24.dp))
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = TextStyle(color = if (lit) skin.keyLit else skin.keyText, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                Text(sub, style = TextStyle(color = skin.keyText.copy(alpha = 0.75f), fontSize = 12.sp))
            }
        }
    }
}
