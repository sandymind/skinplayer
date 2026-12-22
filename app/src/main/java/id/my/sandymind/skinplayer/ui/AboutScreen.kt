package id.my.sandymind.skinplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.BuildConfig
import id.my.sandymind.skinplayer.R
import id.my.sandymind.skinplayer.skin.Skin

private const val PRIVACY = "https://github.com/sandymind/skinplayer/blob/master/PRIVACY.md"
private const val SAWERIA = "https://saweria.co/sandymind"
private const val WEBSITE = "https://sandymind.my.id"

@Composable
fun AboutScreen(skin: Skin, version: String, indonesian: Boolean, onLanguage: (Boolean) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    val text = TextStyle(color = skin.text, textAlign = TextAlign.Center)
    val key = TextStyle(color = skin.keyText, fontSize = 14.sp, fontWeight = FontWeight.Medium)

    SkinBackground(skin) {
        Column(Modifier.screenFrame(skin)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("About", "Tentang"), style = TextStyle(color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The logo is black, so it sits on a light plate to stay visible on dark skins.
                Image(
                    painterResource(R.drawable.sandymind_logo), "Sandy Mind",
                    Modifier.size(112.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFF4F4F2)).padding(14.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text("SkinPlayer", style = text.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold))
                Text("${tr("Version", "Versi")} $version · Sandy Mind, Palu", style = text.copy(fontSize = 13.sp))
                Spacer(Modifier.height(10.dp))
                Text(
                    tr(
                        "An offline music player with swappable skins and a live equalizer. No ads, no account, no tracking by Sandy Mind.",
                        "Pemutar musik offline dengan skin yang bisa diganti dan equalizer yang bergerak mengikuti lagu. Tanpa iklan, tanpa akun, tanpa pelacakan oleh Sandy Mind.",
                    ),
                    style = text.copy(fontSize = 14.sp),
                )
                Spacer(Modifier.height(16.dp))
                Text(tr("Language", "Bahasa"), style = text.copy(fontSize = 13.sp))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkinKey(skin, { onLanguage(false) }, Modifier.width(110.dp).height(40.dp), lit = !indonesian) {
                        Text("English", style = if (!indonesian) key.copy(color = skin.keyLit) else key)
                    }
                    SkinKey(skin, { onLanguage(true) }, Modifier.width(110.dp).height(40.dp), lit = indonesian) {
                        Text("Indonesia", style = if (indonesian) key.copy(color = skin.keyLit) else key)
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (BuildConfig.DONATIONS) {
                Text(tr("Like this app? Support Sandy Mind:", "Suka aplikasi ini? Dukung Sandy Mind:"), style = text.copy(fontSize = 14.sp))
                Spacer(Modifier.height(10.dp))
                SkinKey(skin, { open(SAWERIA) }, Modifier.fillMaxWidth().height(44.dp)) { Text("Saweria · saweria.co/sandymind", style = key) }
                Spacer(Modifier.height(12.dp))
                Image(painterResource(R.drawable.sandymind_qris), "QRIS", Modifier.fillMaxWidth(0.75f).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.height(12.dp))
                }
                SkinKey(skin, { open(WEBSITE) }, Modifier.fillMaxWidth().height(44.dp)) { Text("sandymind.my.id", style = key) }
                Spacer(Modifier.height(10.dp))
                SkinKey(skin, { open(PRIVACY) }, Modifier.fillMaxWidth().height(44.dp)) { Text(tr("Privacy policy", "Kebijakan privasi"), style = key) }
                Spacer(Modifier.height(18.dp))
                Text(
                    tr("Built with AndroidX (Media3, Compose) and kotlinx.coroutines, Apache 2.0; jaudiotagger, LGPL-2.1; Google Cast and code scanner by Google. Skins are original designs.", "Dibuat dengan AndroidX (Media3, Compose) dan kotlinx.coroutines, Apache 2.0; jaudiotagger, LGPL-2.1; Google Cast dan pemindai kode dari Google. Semua skin adalah desain orisinal."),
                    style = text.copy(fontSize = 12.sp, color = skin.text.copy(alpha = 0.7f)),
                )
            }
            BottomBar(skin, onBack)
        }
    }
}
