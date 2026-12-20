package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import id.my.sandymind.skinplayer.skin.Skin

/** A dialog drawn as a small piece of the skin's body. */
@Composable
fun SkinDialog(skin: Skin, title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(skin.background.first())) {
            Column(
                Modifier.fillMaxWidth().skinBody(skin, RoundedCornerShape(26.dp)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = TextStyle(color = skin.text, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                content()
            }
        }
    }
}

@Composable
fun DialogText(skin: Skin, text: String, alpha: Float = 0.85f) =
    Text(text, style = TextStyle(color = skin.text.copy(alpha = alpha), fontSize = 14.sp))

/** A full-width key inside a dialog. */
@Composable
fun DialogKey(skin: Skin, label: String, onClick: () -> Unit, lit: Boolean = false) {
    SkinKey(skin, onClick, Modifier.fillMaxWidth().height(46.dp), lit = lit) {
        Text(label, style = TextStyle(color = if (lit) skin.keyLit else skin.keyText, fontSize = 14.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
fun DialogKeys(skin: Skin, cancel: String, ok: String, onCancel: () -> Unit, onOk: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) { DialogKey(skin, cancel, onCancel) }
        Box(Modifier.weight(1f)) { DialogKey(skin, ok, onOk, lit = true) }
    }
}

/** A text field drawn like the LCD. */
@Composable
fun LcdField(skin: Skin, value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean = true, minHeight: Int = 0) {
    val style = TextStyle(color = skin.lcdText, fontFamily = skin.font, fontSize = 15.sp)
    Box(
        Modifier.fillMaxWidth().heightIn(min = minHeight.dp).clip(RoundedCornerShape(10.dp))
            .background(skin.lcdBg)
            .padding(12.dp)
    ) {
        if (value.isEmpty()) Text(hint, style = style.copy(color = skin.lcdText.copy(alpha = 0.5f)))
        BasicTextField(value, onChange, singleLine = singleLine, textStyle = style, cursorBrush = SolidColor(skin.lcdText), modifier = Modifier.fillMaxWidth())
    }
}

/** A tappable menu line in a dialog. */
@Composable
fun MenuLine(skin: Skin, label: String, onClick: () -> Unit, sub: String? = null) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 6.dp)) {
        Text(label, style = TextStyle(color = skin.text, fontSize = 15.sp, fontWeight = FontWeight.Medium))
        if (sub != null) {
            Spacer(Modifier.height(2.dp))
            Text(sub, style = TextStyle(color = skin.text.copy(alpha = 0.65f), fontSize = 12.sp))
        }
    }
}

@Composable
fun CenteredNote(text: String, style: TextStyle, modifier: Modifier = Modifier) =
    Box(modifier.padding(12.dp), contentAlignment = Alignment.Center) { Text(text, style = style) }
