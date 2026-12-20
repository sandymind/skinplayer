package id.my.sandymind.skinplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf

/** true = Bahasa Indonesia, false = English. Toggled in About. */
val LocalIndonesian = compositionLocalOf { true }

@Composable
fun tr(en: String, id: String): String = if (LocalIndonesian.current) id else en
