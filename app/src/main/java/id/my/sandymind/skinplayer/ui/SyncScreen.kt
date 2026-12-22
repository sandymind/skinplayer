package id.my.sandymind.skinplayer.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import id.my.sandymind.skinplayer.library.formatSize
import id.my.sandymind.skinplayer.skin.Skin
import id.my.sandymind.skinplayer.sync.Pc
import id.my.sandymind.skinplayer.sync.SyncManager
import id.my.sandymind.skinplayer.sync.SyncPlan
import id.my.sandymind.skinplayer.sync.SyncProblem
import id.my.sandymind.skinplayer.sync.SyncState

/** Pairing with MediaTools on the PC, and copying its music folder to this phone. */
@Composable
fun SyncScreen(skin: Skin, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val pc = SyncManager.pc
    val state = SyncManager.state
    var typing by remember { mutableStateOf(false) }
    var unpairing by remember { mutableStateOf(false) }
    var explainExact by remember { mutableStateOf(false) }
    val notOurs = tr("That is not a MediaTools sync code.", "Itu bukan kode sync MediaTools.")
    val noScanner = tr("The scanner is not available. Type the code instead.", "Pemindai tidak tersedia. Ketik kodenya saja.")
    fun toast(s: String) = Toast.makeText(context, s, Toast.LENGTH_LONG).show()
    fun scan() {
        // Google's scanner screen: no camera permission needed.
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { b -> Pc.fromQr(b.rawValue.orEmpty())?.let { SyncManager.pair(it) } ?: toast(notOurs) }
            .addOnFailureListener { e ->
                // Leaving the scanner with Back arrives here too, as INTERNAL.
                val left = (e as? MlKitException)?.errorCode in listOf(MlKitException.CODE_SCANNER_CANCELLED, MlKitException.INTERNAL)
                if (!left) toast(noScanner)
            }
    }

    SkinBackground(skin) {
        Column(Modifier.screenFrame(skin)) {
            TitleBar(skin, tr("PC sync", "Sync PC"), null)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pc == null) {
                    DialogText(skin, tr(
                        "Copies new songs between a PC folder and this phone.\n\n1. Open MediaTools on the PC, tab Phone Sync.\n2. Choose the music folder.\n3. Scan the QR code it shows.\n\nPhone and PC must be on the same Wi-Fi.",
                        "Menyalin lagu baru antara sebuah folder di PC dan HP ini.\n\n1. Buka MediaTools di PC, tab Sync HP.\n2. Pilih folder musiknya.\n3. Pindai kode QR yang tampil.\n\nHP dan PC harus di Wi-Fi yang sama."))
                    SettingLine(skin, Icons.Rounded.QrCodeScanner, tr("Scan QR", "Pindai QR"), tr("Shown by MediaTools", "Tampil di MediaTools"), onClick = ::scan)
                    SettingLine(skin, Icons.Rounded.Keyboard, tr("Type the code", "Ketik kode"), tr("16 letters and digits", "16 huruf dan angka")) { typing = true }
                } else {
                    val busy = state is SyncState.Running || state == SyncState.Checking
                    SettingLine(skin, Icons.Rounded.Sync, if (busy) tr("Syncing…", "Sedang sync…") else tr("Sync now", "Sync sekarang"),
                        pc.name + " · " + if (SyncManager.connected) tr("connected", "terhubung") else tr("not connected", "tidak terhubung"), lit = busy) {
                        if (!busy) SyncManager.check(SyncManager.Origin.PHONE)
                    }
                    SyncStatus(skin, state)
                    SettingLine(skin, Icons.Rounded.CheckCircle, tr("Always allow", "Selalu setuju"),
                        if (SyncManager.always) tr("On: new songs are copied without asking", "Aktif: lagu baru disalin tanpa bertanya")
                        else tr("Off: asks before every copy", "Mati: bertanya setiap kali"), lit = SyncManager.always) { SyncManager.chooseAlways(!SyncManager.always) }
                    SettingLine(skin, Icons.Rounded.Upload, tr("Send to PC", "Kirim ke PC"),
                        if (SyncManager.send) tr("On: songs only this phone has go to the PC folder", "Aktif: lagu yang hanya ada di HP ini dikirim ke folder PC")
                        else tr("Off: songs only come from the PC", "Mati: lagu hanya datang dari PC"), lit = SyncManager.send) { SyncManager.chooseSend(!SyncManager.send) }
                    SettingLine(skin, Icons.Rounded.ContentCopy, tr("Exact copy", "Samakan persis"),
                        if (SyncManager.exact) tr("On: synced songs deleted on the PC are deleted here too, after asking", "Aktif: lagu hasil sync yang dihapus di PC ikut dihapus di sini, setelah bertanya")
                        else tr("Off: songs deleted on the PC stay here", "Mati: lagu yang dihapus di PC tetap ada di sini"), lit = SyncManager.exact) {
                        if (SyncManager.exact) SyncManager.chooseExact(false) else explainExact = true
                    }
                    SettingLine(skin, Icons.Rounded.LinkOff, tr("Unpair", "Putuskan"), tr("Songs stay on the phone", "Lagu tetap ada di HP")) { unpairing = true }
                    DialogText(skin, tr(
                        "Only Music/MediaTools is synced. Nothing on the PC is ever replaced or deleted. The Sync button on the PC works while SkinPlayer is open or playing; otherwise it starts the next time you open the app.",
                        "Yang disamakan hanya Music/MediaTools. Tidak ada lagu di PC yang ditimpa atau dihapus. Tombol Sync di PC langsung bekerja saat SkinPlayer terbuka atau memutar lagu; selain itu, mulai saat aplikasi dibuka lagi."), 0.65f)
                }
            }
            BottomBar(skin, onBack)
        }
    }

    if (typing) {
        var code by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        val bad = tr("The code has 16 letters and digits.", "Kodenya 16 huruf dan angka.")
        SkinDialog(skin, tr("Type the code", "Ketik kode"), { typing = false }) {
            LcdField(skin, code, { code = it }, "ABCD-EFGH-IJKL-MNOP")
            LcdField(skin, address, { address = it }, tr("PC address (optional)", "Alamat PC (opsional)"))
            DialogKeys(skin, tr("Cancel", "Batal"), tr("Connect", "Hubungkan"), { typing = false }) {
                val c = Pc.cleanCode(code)
                if (c == null) toast(bad) else {
                    SyncManager.pair(Pc(listOf(address.trim()).filter { it.isNotEmpty() }, Pc.PORT, c, "PC"))
                    typing = false
                }
            }
        }
    }
    if (explainExact) SkinDialog(skin, tr("Exact copy", "Samakan persis"), { explainExact = false }) {
        DialogText(skin, tr(
            "Songs you delete in the PC folder will also be deleted from this phone at the next sync. Only songs that sync copied here are ever deleted, and you are asked each time.",
            "Lagu yang Anda hapus di folder PC juga akan dihapus dari HP ini saat sync berikutnya. Hanya lagu hasil sync yang bisa terhapus, dan Anda selalu ditanya dulu."))
        DialogKeys(skin, tr("Cancel", "Batal"), tr("Turn on", "Aktifkan"), { explainExact = false }) { SyncManager.chooseExact(true); explainExact = false }
    }
    if (unpairing) SkinDialog(skin, tr("Unpair ${pc?.name}?", "Putuskan ${pc?.name}?"), { unpairing = false }) {
        DialogKeys(skin, tr("Cancel", "Batal"), tr("Unpair", "Putuskan"), { unpairing = false }) { SyncManager.unpair(); unpairing = false }
    }
}

@Composable
private fun SyncStatus(skin: Skin, state: SyncState) {
    when (state) {
        SyncState.Idle, is SyncState.Ask -> {}
        SyncState.Checking -> DialogText(skin, tr("Comparing with the PC…", "Membandingkan dengan PC…"))
        is SyncState.Running -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${(state.done + 1).coerceAtMost(state.total)}/${state.total} ${if (state.sending) "↑" else "↓"} ${state.name}", maxLines = 1,
                style = TextStyle(color = skin.text, fontSize = 14.sp, fontWeight = FontWeight.Medium))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(skin.text.copy(alpha = 0.2f))) {
                Box(Modifier.fillMaxWidth(state.fraction.coerceIn(0f, 1f)).fillMaxHeight().background(skin.text))
            }
            DialogKey(skin, tr("Cancel", "Batal"), { SyncManager.cancel() })
        }
        is SyncState.Done -> DialogText(skin, when {
            state.failed > 0 -> tr("${state.copied + state.sent} songs copied, ${state.failed} failed. Sync again to retry.", "${state.copied + state.sent} lagu disalin, ${state.failed} gagal. Sync lagi untuk mengulang.")
            state.copied + state.removed + state.sent == 0 -> tr("✓ Already the same as the PC.", "✓ Sudah sama dengan PC.")
            else -> tr("✓ ${state.copied} songs copied", "✓ ${state.copied} lagu disalin") +
                (if (state.sent > 0) tr(", ${state.sent} sent to the PC", ", ${state.sent} dikirim ke PC") else "") +
                if (state.removed > 0) tr(", ${state.removed} deleted", ", ${state.removed} dihapus") else ""
        })
        is SyncState.Problem -> DialogText(skin, when (state.what) {
            SyncProblem.UNREACHABLE -> tr("The PC was not found. Check that MediaTools is open, both are on the same Wi-Fi, and Windows Firewall allows MediaTools.",
                "PC tidak ditemukan. Pastikan MediaTools terbuka, keduanya di Wi-Fi yang sama, dan Windows Firewall mengizinkan MediaTools.")
            SyncProblem.WRONG_CODE -> tr("The PC has a new code. Unpair, then scan the QR again.", "Kode di PC sudah berganti. Putuskan, lalu pindai QR lagi.")
            SyncProblem.NO_FOLDER -> tr("The music folder is missing on the PC.", "Folder musik di PC tidak ditemukan.")
            SyncProblem.NO_PERMISSION -> tr("SkinPlayer needs access to music on this phone.", "SkinPlayer perlu izin akses musik di HP ini.")
            SyncProblem.NO_SPACE -> tr("Not enough free space on the phone.", "Ruang kosong di HP tidak cukup.")
            SyncProblem.PC_FULL -> tr("Not enough free space on the PC.", "Ruang kosong di PC tidak cukup.")
            SyncProblem.FAILED -> tr("Sync failed. Try again.", "Sync gagal. Coba lagi.")
        })
    }
}

/** The question before copying, over whatever screen is open. */
@Composable
fun SyncAskDialog(skin: Skin, plan: SyncPlan) {
    val name = SyncManager.pc?.name.orEmpty()
    SkinDialog(skin, tr("Sync with $name?", "Sync dengan $name?"), { SyncManager.decline() }) {
        if (plan.add.isNotEmpty()) DialogText(skin, tr("↓ ${plan.add.size} new songs to this phone", "↓ ${plan.add.size} lagu baru ke HP ini"))
        if (plan.update.isNotEmpty()) DialogText(skin, tr("↓ ${plan.update.size} changed songs, replaced here", "↓ ${plan.update.size} lagu berubah, diganti di HP"))
        if (plan.send.isNotEmpty()) DialogText(skin, tr("↑ ${plan.send.size} songs to the PC", "↑ ${plan.send.size} lagu ke PC"))
        if (plan.copy.isNotEmpty() || plan.send.isNotEmpty()) DialogText(skin, formatSize(plan.bytes + plan.send.sumOf { it.size }), 0.65f)
        if (plan.remove.isNotEmpty()) DialogText(skin, tr("${plan.remove.size} songs will be DELETED from this phone: ", "${plan.remove.size} lagu akan DIHAPUS dari HP ini: ") +
            plan.remove.take(5).joinToString(", ") { it.substringAfterLast("/").substringBeforeLast(".") } + if (plan.remove.size > 5) "…" else "")
        DialogKeys(skin, tr("Not now", "Nanti"), tr("Allow", "Setuju"), { SyncManager.decline() }) { SyncManager.accept() }
        if (!SyncManager.always && plan.remove.isEmpty())
            DialogKey(skin, tr("Always allow this PC", "Selalu setuju untuk PC ini"), { SyncManager.chooseAlways(true); SyncManager.accept() })
    }
}
