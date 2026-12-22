package id.my.sandymind.skinplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import id.my.sandymind.skinplayer.cast.CAST_RECEIVER
import id.my.sandymind.skinplayer.cast.CastState
import id.my.sandymind.skinplayer.skin.Skin

/** Lists the Cast devices on the Wi-Fi; picking one moves the music there, "Stop" brings it back. */
@Composable
fun CastDialog(skin: Skin, onClose: () -> Unit) {
    val context = LocalContext.current
    val router = remember { MediaRouter.getInstance(context) }
    val selector = remember {
        MediaRouteSelector.Builder().addControlCategory(CastMediaControlIntent.categoryForCast(CAST_RECEIVER)).build()
    }
    fun found() = router.routes.filter { !it.isDefault && it.isEnabled && it.matchesSelector(selector) }
    var routes by remember { mutableStateOf(found()) }
    DisposableEffect(Unit) {
        val callback = object : MediaRouter.Callback() {
            override fun onRouteAdded(r: MediaRouter, route: MediaRouter.RouteInfo) { routes = found() }
            override fun onRouteRemoved(r: MediaRouter, route: MediaRouter.RouteInfo) { routes = found() }
            override fun onRouteChanged(r: MediaRouter, route: MediaRouter.RouteInfo) { routes = found() }
        }
        router.addCallback(selector, callback, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN)
        onDispose { router.removeCallback(callback) }
    }
    val casting = CastState.device
    SkinDialog(skin, if (casting != null) tr("Casting to $casting", "Cast ke $casting") else tr("Cast to a device", "Cast ke perangkat"), onClose) {
        if (casting != null) {
            fun shift(by: Int) {
                CastState.eqDelayMs = (CastState.eqDelayMs + by).coerceIn(-2000, 2000)
                Prefs(context).castEqDelay = CastState.eqDelayMs
            }
            val ms = CastState.eqDelayMs
            DialogText(skin, tr("Equalizer timing: ", "Waktu equalizer: ") + when {
                ms == 0 -> tr("normal", "normal")
                ms > 0 -> tr("$ms ms later", "$ms ms lebih lambat")
                else -> tr("${-ms} ms earlier", "${-ms} ms lebih cepat")
            })
            DialogText(skin, tr("Adjust it if the bars don't match what you hear.", "Atur bila gerak bar tidak pas dengan suaranya."), 0.7f)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { DialogKey(skin, tr("− Earlier", "− Lebih cepat"), { shift(-100) }) }
                Box(Modifier.weight(1f)) { DialogKey(skin, tr("Later +", "Lebih lambat +"), { shift(100) }) }
            }
            DialogKey(skin, tr("Stop casting", "Hentikan cast"), { router.unselect(MediaRouter.UNSELECT_REASON_STOPPED); onClose() })
        } else {
            if (routes.isEmpty()) DialogText(skin, tr(
                "Looking for TVs and speakers with Google Cast on this Wi-Fi…",
                "Mencari TV dan speaker dengan Google Cast di Wi-Fi ini…",
            ))
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                routes.forEach { r ->
                    MenuLine(skin, r.name, { router.selectRoute(r); onClose() }, sub = r.description ?: "")
                }
            }
        }
    }
}
