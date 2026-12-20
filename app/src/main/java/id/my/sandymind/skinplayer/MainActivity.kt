package id.my.sandymind.skinplayer

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import id.my.sandymind.skinplayer.library.MusicLibrary
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.playback.PlaybackService
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import id.my.sandymind.skinplayer.skin.SkinRepository
import id.my.sandymind.skinplayer.ui.AboutScreen
import id.my.sandymind.skinplayer.ui.LibraryScreen
import id.my.sandymind.skinplayer.ui.LocalIndonesian
import id.my.sandymind.skinplayer.ui.PlayerScreen
import id.my.sandymind.skinplayer.ui.PlayerUi
import id.my.sandymind.skinplayer.ui.Prefs
import id.my.sandymind.skinplayer.ui.SkinScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { PLAYER, LIBRARY, SKINS, ABOUT }

class MainActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private lateinit var skinRepo: SkinRepository

    private var player by mutableStateOf<PlayerUi?>(null)
    private var controller: MediaController? = null
    private var tracks by mutableStateOf<List<Track>?>(null)
    private var hasPermission by mutableStateOf(false)
    private var skins by mutableStateOf<List<Skin>>(emptyList())
    private var skin by mutableStateOf<Skin?>(null)
    private var eqOverride by mutableStateOf<EqStyle?>(null)
    private var indonesian by mutableStateOf(true)

    private val audioPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        skinRepo = SkinRepository(this)
        eqOverride = prefs.eqOverride
        indonesian = prefs.indonesian
        hasPermission = granted(audioPermission)
        loadSkins()

        setContent {
            val current = skin ?: return@setContent
            var screen by rememberSaveable { mutableStateOf(Screen.PLAYER) }
            var skinMessage by rememberSaveable { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()

            val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                hasPermission = granted(audioPermission)
                reloadLibrary()
            }
            LaunchedEffect(Unit) {
                val want = buildList {
                    if (!hasPermission) add(audioPermission)
                    if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (want.isNotEmpty()) askPermissions.launch(want.toTypedArray())
            }
            val importZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val r = withContext(Dispatchers.IO) { skinRepo.import(uri) }
                    r.onSuccess { s ->
                        loadSkins(); applySkin(s)
                        skinMessage = (if (indonesian) "Skin dipasang: " else "Skin installed: ") + s.name
                    }.onFailure { e ->
                        skinMessage = (if (indonesian) "Gagal impor: " else "Import failed: ") + (e.message ?: e.javaClass.simpleName)
                    }
                }
            }
            LaunchedEffect(current.dark) {
                val style = if (current.dark) SystemBarStyle.dark(AColor.TRANSPARENT)
                else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(style, style)
            }

            CompositionLocalProvider(LocalIndonesian provides indonesian) {
                MaterialTheme(colorScheme = if (current.dark) darkColorScheme() else lightColorScheme()) {
                    when (screen) {
                        Screen.PLAYER -> PlayerScreen(
                            skin = current, player = player, eqStyle = eqOverride ?: current.eq.style,
                            onCycleEq = { setEq((eqOverride ?: current.eq.style).next(), current) },
                            startList = { tracks.orEmpty().filter { it.fromMediaTools }.ifEmpty { tracks.orEmpty() } },
                            onLibrary = { screen = Screen.LIBRARY },
                            onSkins = { skinMessage = null; screen = Screen.SKINS },
                            onAbout = { screen = Screen.ABOUT },
                        )
                        Screen.LIBRARY -> LibraryScreen(
                            skin = current, tracks = tracks, hasPermission = hasPermission, currentId = player?.mediaId,
                            initialTab = prefs.libraryTab, onTab = { prefs.libraryTab = it },
                            onAskPermission = { askPermissions.launch(arrayOf(audioPermission)) },
                            onPlay = { list, i -> player?.play(list, i); screen = Screen.PLAYER },
                            onBack = { screen = Screen.PLAYER },
                        )
                        Screen.SKINS -> SkinScreen(
                            skin = current, skins = skins, eqOverride = eqOverride, message = skinMessage,
                            onPick = { applySkin(it) },
                            onDelete = { s ->
                                skinRepo.delete(s); loadSkins()
                                if (s.id == current.id) applySkin(skins.first())
                            },
                            onEq = { setEq(it, current) },
                            onImport = { importZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                            onBack = { screen = Screen.PLAYER },
                        )
                        Screen.ABOUT -> AboutScreen(
                            skin = current, version = BuildConfig.VERSION_NAME, indonesian = indonesian,
                            onLanguage = { indonesian = it; prefs.indonesian = it },
                            onBack = { screen = Screen.PLAYER },
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        lifecycleScope.launch {
            val c = runCatching { MediaController.Builder(this@MainActivity, token).buildAsync().await() }.getOrNull() ?: return@launch
            controller = c
            player = PlayerUi(c)
        }
    }

    override fun onResume() {
        super.onResume()
        hasPermission = granted(audioPermission)
        reloadLibrary() // picks up songs MediaTools downloaded meanwhile
    }

    override fun onStop() {
        player?.release(); player = null
        controller?.release(); controller = null
        super.onStop()
    }

    private fun reloadLibrary() {
        if (!hasPermission) return
        lifecycleScope.launch { tracks = withContext(Dispatchers.IO) { MusicLibrary.load(this@MainActivity) } }
    }

    private fun loadSkins() {
        skins = skinRepo.all()
        skin = skins.firstOrNull { it.id == prefs.skinId } ?: skins.firstOrNull()
    }

    private fun applySkin(s: Skin) { skin = s; prefs.skinId = s.id }

    /** Choosing the skin's own style clears the override, so the next skin's style applies. */
    private fun setEq(style: EqStyle?, skin: Skin) {
        val v = style?.takeIf { it != skin.eq.style }
        eqOverride = v; prefs.eqOverride = v
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
}
