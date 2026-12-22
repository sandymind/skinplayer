package id.my.sandymind.skinplayer.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import id.my.sandymind.skinplayer.backup.Backup
import id.my.sandymind.skinplayer.backup.BackupInfo
import id.my.sandymind.skinplayer.backup.BackupManager
import id.my.sandymind.skinplayer.skin.Skin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Back up to a file the user keeps, or restore from one after showing what is in it. */
@Composable
fun BackupDialog(skin: Skin, hasPermission: Boolean, onRestored: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val indonesian = LocalIndonesian.current
    val scope = rememberCoroutineScope()
    val manager = remember { BackupManager(context.applicationContext) }
    var busy by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<BackupInfo?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun say(en: String, id: String) = if (indonesian) id else en

    fun <T> work(failed: String, job: () -> T, done: (T) -> Unit) {
        busy = true; message = null
        scope.launch {
            // Finish a restore that has begun, even if the screen goes away.
            val r = withContext(NonCancellable + Dispatchers.IO) { runCatching(job) }
            busy = false
            r.onSuccess(done).onFailure { e ->
                message = if (e is Backup.Companion.NewerFormat) say("This backup was made by a newer SkinPlayer. Update the app first.", "Cadangan ini dibuat SkinPlayer yang lebih baru. Perbarui aplikasinya dulu.")
                else "$failed: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) work(say("Backup failed", "Gagal mencadangkan"), { manager.save(uri) }) { b ->
            message = say("Backup saved: ${b.playlists.size} playlists, ${b.favorites.size} favorites.", "Cadangan disimpan: ${b.playlists.size} playlist, ${b.favorites.size} favorit.")
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) work(say("Can't use this file", "File ini tidak bisa dipakai"), { manager.open(uri) }) { info = it }
    }

    val found = info
    SkinDialog(skin, if (found == null) tr("Back up & restore", "Cadangkan & pulihkan") else tr("Restore this backup?", "Pulihkan cadangan ini?"), { if (!busy) onClose() }) {
        when {
            busy -> DialogText(skin, tr("Working…", "Sedang diproses…"))
            !hasPermission -> {
                DialogText(skin, tr("Allow access to your music first, so songs can be recognized.", "Izinkan akses ke musik dulu, supaya lagunya bisa dikenali."))
                DialogKey(skin, tr("Close", "Tutup"), onClose)
            }
            found != null -> {
                val b = found.backup
                val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, if (indonesian) Locale("id") else Locale.ENGLISH).format(Date(b.created))
                DialogText(skin, tr("Made $date: ${b.playlists.size} playlists, ${b.favorites.size} favorites, ${found.skins} imported skins, play counts and settings.",
                    "Dibuat $date: ${b.playlists.size} playlist, ${b.favorites.size} favorit, ${found.skins} skin impor, hitungan putar, dan setelan."))
                DialogText(skin, tr("They are added to what is here. Nothing is deleted, but settings such as skin and language change to those in the backup.",
                    "Isinya ditambahkan ke yang sudah ada. Tidak ada yang dihapus, tetapi setelan seperti skin dan bahasa mengikuti cadangan."), 0.7f)
                DialogKeys(skin, tr("Cancel", "Batal"), tr("Restore", "Pulihkan"), { info = null }) {
                    work(say("Restore failed", "Gagal memulihkan"), { manager.restore(found, say("(backup)", "(cadangan)")) }) { r ->
                        info = null
                        message = say("Restored: ${r.playlists} playlists added, ${r.favorites} favorites, ${r.skins} skins added.", "Dipulihkan: ${r.playlists} playlist ditambahkan, ${r.favorites} favorit, ${r.skins} skin ditambahkan.") +
                            if (r.missing > 0) say(" ${r.missing} favorites aren't on this phone; copy the songs and restore again.", " ${r.missing} favorit tidak ada di HP ini; salin lagunya lalu pulihkan lagi.") else ""
                        onRestored()
                    }
                }
            }
            else -> {
                message?.let { DialogText(skin, it, 1f) }
                DialogText(skin, tr("Saves playlists, favorites, play counts, settings and imported skins to one file. Songs and the PC pairing are not included.",
                    "Menyimpan playlist, favorit, hitungan putar, setelan, dan skin impor ke satu file. Lagu dan sambungan ke PC tidak ikut."), 0.7f)
                DialogKey(skin, tr("Back up to a file…", "Cadangkan ke file…"), {
                    val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    runCatching { create.launch("SkinPlayer-backup-$day.zip") }.onFailure { message = say("No file manager found.", "Pengelola file tidak ditemukan.") }
                }, lit = true)
                DialogKey(skin, tr("Restore from a file…", "Pulihkan dari file…"), {
                    runCatching { pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
                        .onFailure { message = say("No file manager found.", "Pengelola file tidak ditemukan.") }
                })
                DialogKey(skin, tr("Close", "Tutup"), onClose)
            }
        }
    }
}
