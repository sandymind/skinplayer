package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.my.sandymind.skinplayer.skin.Skin

/**
 * The back key and a screen's tabs / actions, at the bottom where the thumb is when the phone
 * is held in one hand. The tabs scroll sideways when they don't fit.
 */
@Composable
fun BottomBar(skin: Skin, onBack: (() -> Unit)?, content: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            SkinKey(skin, onBack, Modifier.size(48.dp), round = true) { GlyphIcon(Glyph.BACK, skin.keyText, 18.dp) }
            Spacer(Modifier.width(10.dp))
        }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = content,
        )
    }
}
