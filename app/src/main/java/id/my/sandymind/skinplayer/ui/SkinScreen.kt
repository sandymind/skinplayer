package id.my.sandymind.skinplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import kotlin.math.sin

@Composable
fun SkinScreen(
    skin: Skin,
    skins: List<Skin>,
    eqOverride: EqStyle?,
    message: String?,
    onPick: (Skin) -> Unit,
    onDelete: (Skin) -> Unit,
    onEq: (EqStyle?) -> Unit,
    onImport: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val text = TextStyle(color = skin.text)
    val key = TextStyle(color = skin.keyText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    SkinBackground(skin) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).skinBody(skin).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkinKey(skin, onBack, Modifier.size(44.dp), round = true) { GlyphIcon(Glyph.BACK, skin.keyText, 18.dp) }
                Spacer(Modifier.width(12.dp))
                Text("Skin", style = text.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(14.dp))
            Text(tr("Equalizer", "Equalizer"), style = text.copy(fontSize = 13.sp))
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val opts = listOf(null to tr("Skin's", "Ikut skin"), EqStyle.LED to "LED", EqStyle.LCD to "LCD", EqStyle.SCOPE to tr("Scope", "Osilo"))
                opts.forEach { (style, label) ->
                    val lit = eqOverride == style
                    SkinKey(skin, { onEq(style) }, Modifier.weight(1f).height(40.dp), lit = lit) {
                        Text(label, style = if (lit) key.copy(color = skin.keyLit) else key, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(skins, key = { it.id }) { s ->
                    SkinCard(s, selected = s.id == skin.id, text = text, onClick = { onPick(s) },
                        onDelete = if (s.builtIn) null else ({ onDelete(s) }), deleteLabel = tr("Delete", "Hapus"), keyStyle = key, current = skin)
                }
            }
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message, style = text.copy(fontSize = 13.sp))
            }
            Spacer(Modifier.height(10.dp))
            SkinKey(skin, onImport, Modifier.fillMaxWidth().height(46.dp)) {
                Text(tr("Import skin (.zip)", "Impor skin (.zip)"), style = key.copy(fontSize = 14.sp))
            }
        }
    }
}

/** A small live preview of a skin: its background, body, LCD and a still spectrum. */
@Composable
private fun SkinCard(
    s: Skin, selected: Boolean, text: TextStyle, onClick: () -> Unit,
    onDelete: (() -> Unit)?, deleteLabel: String, keyStyle: TextStyle, current: Skin,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) current.accent else current.edge.copy(alpha = 0.5f), shape)
            .clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 92.dp, height = 120.dp).clip(RoundedCornerShape(12.dp)).drawBehind { drawSkinBackground(s, 0.6f) }) {
            Column(Modifier.fillMaxSize().padding(8.dp).skinBody(s, RoundedCornerShape(12.dp)).padding(6.dp)) {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(5.dp)).drawBehind { drawRect(s.lcdBg) }.padding(4.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val n = 8; val w = size.width / n
                        for (i in 0 until n) {
                            val h = size.height * (0.3f + 0.6f * ((sin(i * 1.7f) + 1f) / 2f)) * (1f - i * 0.06f)
                            drawRect(if (h > size.height * 0.6f) s.eq.mid else s.eq.low, Offset(i * w + 1, size.height - h), Size(w - 2, h))
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) { Box(Modifier.weight(1f).height(10.dp).clip(keyShapeOf(s)).drawBehind { drawRect(s.keyBg) }) }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.name, style = text.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold))
            if (s.author.isNotBlank()) Text(s.author, style = text.copy(fontSize = 12.sp, color = current.text.copy(alpha = 0.7f)))
            Text(
                when (s.eq.style) { EqStyle.LED -> "LED bar"; EqStyle.LCD -> "LCD"; EqStyle.SCOPE -> "Scope" },
                style = text.copy(fontSize = 12.sp, color = current.text.copy(alpha = 0.7f)),
            )
            if (selected) Text("✓", style = text.copy(fontSize = 16.sp, color = current.accent, fontWeight = FontWeight.Bold))
        }
        if (onDelete != null) SkinKey(current, onDelete, Modifier.height(36.dp)) {
            Text(deleteLabel, style = keyStyle, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}
