package id.my.sandymind.skinplayer

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import id.my.sandymind.skinplayer.cast.CastState
import id.my.sandymind.skinplayer.interop.MediaToolsLink
import id.my.sandymind.skinplayer.library.MusicLibrary
import id.my.sandymind.skinplayer.library.Track
import id.my.sandymind.skinplayer.library.formatSize
import id.my.sandymind.skinplayer.lyrics.LyricsStatus
import id.my.sandymind.skinplayer.lyrics.RomaLyricsLink
import id.my.sandymind.skinplayer.playback.PlaybackService
import id.my.sandymind.skinplayer.playlist.Playlist
import id.my.sandymind.skinplayer.playlist.PlaylistItem
import id.my.sandymind.skinplayer.playlist.PlaylistStore
import id.my.sandymind.skinplayer.skin.EqStyle
import id.my.sandymind.skinplayer.skin.Skin
import id.my.sandymind.skinplayer.skin.SkinRepository
import id.my.sandymind.skinplayer.tags.TagData
import id.my.sandymind.skinplayer.tags.TagEditor
import id.my.sandymind.skinplayer.ui.ArtCache
import id.my.sandymind.skinplayer.ui.TagScreen
import id.my.sandymind.skinplayer.ui.AboutScreen
import id.my.sandymind.skinplayer.ui.BackupDialog
import id.my.sandymind.skinplayer.ui.HomeScreen
import id.my.sandymind.skinplayer.ui.NavBar
import id.my.sandymind.skinplayer.ui.NavTab
import id.my.sandymind.skinplayer.ui.SettingsScreen
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Modifier
import id.my.sandymind.skinplayer.ui.skinBody
import id.my.sandymind.skinplayer.ui.SkinBackground
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import id.my.sandymind.skinplayer.playlist.PlaylistMatcher
import id.my.sandymind.skinplayer.ui.ArtLyrics
import id.my.sandymind.skinplayer.ui.SongSort
import id.my.sandymind.skinplayer.ui.LocalFullScreen
import id.my.sandymind.skinplayer.ui.LocalSharedBackground
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import id.my.sandymind.skinplayer.ui.DialogKey
import id.my.sandymind.skinplayer.ui.DialogKeys
import id.my.sandymind.skinplayer.ui.DialogText
import id.my.sandymind.skinplayer.ui.FullscreenScreen
import id.my.sandymind.skinplayer.ui.LibraryScreen
import id.my.sandymind.skinplayer.ui.LocalIndonesian
import id.my.sandymind.skinplayer.ui.LyricsMode
import id.my.sandymind.skinplayer.ui.MenuLine
import id.my.sandymind.skinplayer.ui.NameDialog
import id.my.sandymind.skinplayer.ui.PlayerScreen
import id.my.sandymind.skinplayer.ui.PlayerUi
import id.my.sandymind.skinplayer.ui.PlaylistActions
import id.my.sandymind.skinplayer.ui.PlaylistScreen
import id.my.sandymind.skinplayer.ui.Prefs
import id.my.sandymind.skinplayer.ui.SkinDialog
import id.my.sandymind.skinplayer.ui.SkinScreen
import id.my.sandymind.skinplayer.ui.SyncAskDialog
import id.my.sandymind.skinplayer.ui.SyncScreen
import id.my.sandymind.skinplayer.sync.SyncManager
import id.my.sandymind.skinplayer.sync.SyncState
import id.my.sandymind.skinplayer.ui.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { HOME, PLAYER, LIBRARY, PLAYLISTS, FULL, SKINS, ABOUT, TAGS, SETTINGS, SYNC }

/** Dialogs opened from outside a screen. */
private sealed interface Popup {
    data class TrackMenu(val track: Track) : Popup
    data class AddTo(val track: Track) : Popup
    data class ConfirmDelete(val track: Track) : Popup
    data object NeedRomaLyrics : Popup
    data object NeedMediaTools : Popup
    data object Backup : Popup
}

class MainActivity : ComponentActivity() {
    private lateinit var prefs: Prefs
    private lateinit var skinRepo: SkinRepository
    private lateinit var playlistStore: PlaylistStore
    private lateinit var lyrics: RomaLyricsLink

    private var player by mutableStateOf<PlayerUi?>(null)
    private var controller: MediaController? = null
    private var tracks by mutableStateOf<List<Track>?>(null)
    private var hasPermission by mutableStateOf(false)
    private var skins by mutableStateOf<List<Skin>>(emptyList())
    private var skin by mutableStateOf<Skin?>(null)
    private var eqOverride by mutableStateOf<EqStyle?>(null)
    private var indonesian by mutableStateOf(true)
    private var lyricsMode by mutableStateOf(LyricsMode.OFF)
    private var playlists by mutableStateOf<List<Playlist>>(emptyList())
    private var screen by mutableStateOf(Screen.PLAYER)
    private var openPlaylist by mutableStateOf<String?>(null)
    private var popup by mutableStateOf<Popup?>(null)
    private var resumed by mutableStateOf(false)
    private var mediaToolsCanImport by mutableStateOf(false)
    private var editing by mutableStateOf<Track?>(null)
    private var tagSaving by mutableStateOf(false)
    private var tagError by mutableStateOf<String?>(null)
    private var tagsFrom = Screen.PLAYER
    private var favorites by mutableStateOf<Set<Long>>(emptySet())
    private var addFolder by mutableStateOf<String?>(null)
    private var classic by mutableStateOf(false)
    private var songSort by mutableStateOf(SongSort.ACTIVITY)
    private var playlistSort by mutableStateOf(SongSort.ORDER)
    private var artMode by mutableStateOf(false)
    private var artLyrics by mutableStateOf(ArtLyrics.WITH_LYRICS)
    /** Name of the playlist being played; null when the queue came from elsewhere. */
    private var queueName by mutableStateOf<String?>(null)
    private var libraryFolder by mutableStateOf("Music/MediaTools/")
    // Where sub-screens return to.
    private var playlistsFrom = Screen.PLAYER
    /** What the Library tab shows: the library, or the playlists opened from it until Back is pressed there. */
    private var libraryPage by mutableStateOf(Screen.LIBRARY)
    private var skinsFrom = Screen.PLAYER
    private var settingsFrom = Screen.HOME

    private val audioPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    // ── Deleting songs: Android asks the user itself for files other apps (MediaTools) made. ──
    private var pendingDelete: Track? = null
    private val deleteRequest = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val t = pendingDelete ?: return@registerForActivityResult
        pendingDelete = null
        if (r.resultCode != RESULT_OK) return@registerForActivityResult
        // Android 11+ already deleted it; Android 10 only granted access, so delete now.
        if (Build.VERSION.SDK_INT < 30) runCatching { contentResolver.delete(t.uri, null, null) }
        onDeleted(t)
    }

    // ── Saving tags: like deleting, Android asks first for files other apps made. ──
    private var pendingTags: Pair<Track, TagData>? = null
    private val writeRequest = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val (t, data) = pendingTags ?: return@registerForActivityResult
        pendingTags = null
        if (r.resultCode == RESULT_OK) writeTags(t, data) else tagSaving = false
    }

    private fun openTags(t: Track, from: Screen) {
        editing = t; tagError = null; tagSaving = false; tagsFrom = from; screen = Screen.TAGS
    }

    private fun saveTags(t: Track, data: TagData) {
        tagSaving = true; tagError = null
        if (Build.VERSION.SDK_INT >= 30) {
            pendingTags = t to data
            val pi = MediaStore.createWriteRequest(contentResolver, listOf(t.uri))
            writeRequest.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else writeTags(t, data)
    }

    private fun writeTags(t: Track, data: TagData) {
        val id = t.uri.toString()
        val wasCurrent = player?.mediaId == id
        val wasPlaying = wasCurrent && player?.playing == true
        val at = if (wasCurrent) player?.positionNow() ?: 0L else 0L
        // The player must not read the file while it is rewritten.
        if (wasCurrent) player?.pause()
        lifecycleScope.launch {
            TagEditor.write(this@MainActivity, t.uri, data).onSuccess {
                val updated = t.copy(title = data.title.ifBlank { t.title }, artist = data.artist, album = data.album)
                player?.reload(updated.toMediaItem(), at, wasPlaying)
                ArtCache.invalidate()
                tracks = tracks?.map { if (it.id == t.id) updated else it }
                reloadLibrary()
                tagSaving = false
                toast(if (indonesian) "Tag disimpan" else "Tags saved")
                screen = tagsFrom
            }.onFailure { e ->
                if (Build.VERSION.SDK_INT < 30 && e is RecoverableSecurityException) {
                    pendingTags = t to data
                    writeRequest.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                    return@launch
                }
                tagSaving = false
                if (wasPlaying) player?.toggle()
                tagError = (if (indonesian) "Gagal menyimpan: " else "Couldn't save: ") + (e.message ?: e.javaClass.simpleName)
            }
        }
    }

    private var pendingImportLink: String? = null
    private val importRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val link = pendingImportLink
        pendingImportLink = null
        if (r.resultCode != RESULT_OK) return@registerForActivityResult
        val (name, items) = MediaToolsLink.parseResult(r.data) ?: return@registerForActivityResult
        val p = Playlist(PlaylistStore.newId(), name.ifBlank { "Playlist" }, items, link)
        savePlaylists(playlists + p)
        openPlaylist = p.id
        screen = Screen.PLAYLISTS
        toast(if (indonesian) "Playlist diimpor: ${items.size} lagu" else "Playlist imported: ${items.size} songs")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        SyncManager.init(this)
        skinRepo = SkinRepository(this)
        playlistStore = PlaylistStore(this)
        lyrics = RomaLyricsLink(this)
        hasPermission = granted(audioPermission)
        loadSaved()
        screen = if (classic) Screen.PLAYER else Screen.HOME

        setContent {
            val current = skin ?: return@setContent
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
            LaunchedEffect(SyncManager.libraryVersion) { if (SyncManager.libraryVersion > 0) reloadLibrary() }
            LaunchedEffect(screen) { applyFullscreen(screen == Screen.FULL) }
            LaunchedEffect(screen, resumed) { CastState.eqVisible = resumed && (screen == Screen.PLAYER || screen == Screen.FULL) }

            // Follow RomaLyrics while its lyrics are on screen, and keep its own notch closed meanwhile.
            val lyricsOn = if (artMode && !classic) artLyrics != ArtLyrics.ART_ONLY else lyricsMode != LyricsMode.OFF
            val showingLyrics = lyricsOn && resumed && lyrics.available &&
                (screen == Screen.PLAYER || screen == Screen.FULL)
            LaunchedEffect(showingLyrics, player?.title) {
                if (!showingLyrics) { lyrics.stop(); return@LaunchedEffect }
                lyrics.start(player?.title.orEmpty())
                while (true) {
                    if (player?.playing == true && lyrics.status == LyricsStatus.LOADED) lyrics.setHostVisible(true)
                    delay(5_000)
                }
            }

            CompositionLocalProvider(LocalIndonesian provides indonesian) {
                MaterialTheme(colorScheme = if (current.dark) darkColorScheme() else lightColorScheme()) {
                  CompositionLocalProvider(LocalFullScreen provides !classic) {
                    val eqStyle = eqOverride ?: current.eq.style
                    val inLibrary = remember(tracks, libraryFolder) { tracks.orEmpty().filter { it.folder.startsWith(libraryFolder, ignoreCase = true) } }
                    val navBar = @Composable {
                        NavBar(current, when (screen) { Screen.HOME -> NavTab.HOME; Screen.LIBRARY, Screen.PLAYLISTS -> NavTab.LIBRARY; else -> NavTab.PLAY }) {
                            screen = when (it) { NavTab.HOME -> Screen.HOME; NavTab.PLAY -> Screen.PLAYER; NavTab.LIBRARY -> if (classic) Screen.LIBRARY else libraryPage }
                        }
                    }
                    val openSettings = { settingsFrom = screen; screen = Screen.SETTINGS }
                    val showPlaylist = { id: String -> openPlaylist = id; playlistsFrom = screen; screen = Screen.PLAYLISTS }
                    // Without the classic keypad, Back from Play or Library goes Home.
                    BackHandler(enabled = !classic && (screen == Screen.PLAYER || screen == Screen.LIBRARY)) { screen = Screen.HOME }
                    val tabScreens = listOf(Screen.HOME, Screen.PLAYER, Screen.LIBRARY)
                    fun tabOf(s: Screen) = when (s) { Screen.HOME -> 0; Screen.PLAYER -> 1; Screen.LIBRARY, Screen.PLAYLISTS -> 2; else -> -1 }
                    val pager = rememberPagerState(tabOf(screen).coerceAtLeast(0)) { 3 }
                    LaunchedEffect(screen) {
                        // Playlists opened in the new look stay in the Library tab until Back.
                        if (!classic && screen == Screen.PLAYLISTS) libraryPage = Screen.PLAYLISTS
                        val at = tabOf(screen)
                        if (at >= 0 && pager.currentPage != at) pager.animateScrollToPage(at)
                    }
                    LaunchedEffect(pager) {
                        snapshotFlow { pager.settledPage }.collect {
                            if (!classic && tabOf(screen) >= 0) screen = if (it == 2) libraryPage else tabScreens[it]
                        }
                    }
                    val playlistPage = @Composable {
                        PlaylistScreen(
                            skin = current, playlists = playlists, tracks = tracks.orEmpty(), currentId = player?.mediaId,
                            playing = player?.playing == true,
                            addFolder = addFolder, onAddFolder = { addFolder = it; prefs.addFolder = it },
                            openId = openPlaylist, onOpen = { openPlaylist = it }, actions = playlistActions(),
                            onBack = { libraryPage = Screen.LIBRARY; screen = playlistsFrom },
                            sort = playlistSort, onSort = { playlistSort = it; prefs.playlistSort = it },
                            onSettings = if (classic) null else openSettings,
                            navBar = null,
                        )
                    }
                    when (screen) {
                        Screen.HOME, Screen.PLAYER, Screen.LIBRARY, Screen.PLAYLISTS -> if (classic && screen == Screen.PLAYLISTS) playlistPage() else {
                            val tabPage: @Composable (Screen) -> Unit = { page ->
                                when (page) {
                            Screen.HOME -> HomeScreen(
                                currentId = player?.mediaId, playing = player?.playing == true, onToggle = { player?.toggle() },
                                onPlayPlaylist = { p -> playPlaylist(p) },
                                skin = current, tracks = inLibrary, playlists = playlists,
                                onPlay = { list, i -> playFrom(list, i) },
                                onShuffleAll = { playFrom(inLibrary.shuffled(), 0) },
                                onOpenPlaylist = showPlaylist, onSettings = openSettings, navBar = {},
                            )
                            Screen.PLAYER -> PlayerScreen(
                                skin = current, player = player, eqStyle = eqStyle,
                                onCycleEq = { setEq(eqStyle.next(), current) },
                                startList = { tracks.orEmpty().filter { it.fromMediaTools }.ifEmpty { tracks.orEmpty() } },
                                onLibrary = { screen = Screen.LIBRARY },
                                onPlaylists = { playlistsFrom = screen; screen = Screen.PLAYLISTS },
                                lyricsMode = lyricsMode, onCycleLyrics = { cycleLyrics() }, link = lyrics,
                                onFullscreen = { screen = Screen.FULL },
                                onArt = { currentTrack()?.let { openTags(it, Screen.PLAYER) } },
                                favorite = currentTrack()?.id in favorites,
                                onFavorite = { currentTrack()?.let { toggleFavorite(it) } },
                                onAddToPlaylist = { currentTrack()?.let { popup = Popup.AddTo(it) } },
                                onSkins = { skinMessage = null; skinsFrom = Screen.PLAYER; screen = Screen.SKINS },
                                onAbout = openSettings,
                                classic = classic,
                                artMode = artMode, artLyrics = artLyrics, queueName = queueName, year = currentTrack()?.year ?: 0,
                                onArtMode = { artMode = !artMode; prefs.artMode = artMode },
                                onCycleArtLyrics = { artLyrics = artLyrics.next(); prefs.artLyrics = artLyrics },
                            )
                            Screen.LIBRARY -> LibraryScreen(
                                skin = current, tracks = tracks, folder = libraryFolder, hasPermission = hasPermission, currentId = player?.mediaId,
                                playing = player?.playing == true, favorites = favorites, playlists = playlists,
                                initialTab = prefs.libraryTab, onTab = { prefs.libraryTab = it },
                            sort = songSort, onSort = { songSort = it; prefs.songSort = it },
                                onAskPermission = { askPermissions.launch(arrayOf(audioPermission)) },
                                // Stay in the list: the row shows what plays, so picking the next song is one tap.
                                onPlay = { list, i -> playFrom(list, i) },
                                onToggle = { player?.toggle() },
                                onTrackMenu = { popup = Popup.TrackMenu(it) },
                                onOpenPlaylist = showPlaylist,
                                onManagePlaylists = { openPlaylist = null; playlistsFrom = screen; screen = Screen.PLAYLISTS },
                                onSettings = if (classic) null else openSettings,
                                onBack = if (classic) ({ screen = Screen.PLAYER }) else null,
                                navBar = null,
                            )
                                    else -> {}
                                }
                            }
                            // Home, Play and Library slide left and right; classic shows one at a time.
                            if (classic) tabPage(screen)
                            // Only the pages slide; the Home / Play / Library bar stays put under them.
                            else SkinBackground(current) {
                                Column(Modifier.fillMaxSize().skinBody(current, RectangleShape, edge = false)) {
                                    HorizontalPager(
                                        pager, Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars),
                                        beyondViewportPageCount = 1, key = { it },
                                    ) {
                                        CompositionLocalProvider(LocalSharedBackground provides true) {
                                            if (it == 2 && libraryPage == Screen.PLAYLISTS) playlistPage() else tabPage(tabScreens[it])
                                        }
                                    }
                                    Box(Modifier.navigationBarsPadding().padding(horizontal = 16.dp)) { navBar() }
                                }
                            }
                        }
                        Screen.FULL -> FullscreenScreen(
                            skin = current, player = player, eqStyle = eqStyle, onCycleEq = { setEq(eqStyle.next(), current) },
                            lyricsMode = lyricsMode, onCycleLyrics = { cycleLyrics() }, link = lyrics,
                            onRotate = { rotate() }, onExit = { screen = Screen.PLAYER },
                            year = currentTrack()?.year ?: 0,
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
                            onBack = { screen = skinsFrom },
                        )
                        Screen.TAGS -> editing?.let { t ->
                            TagScreen(current, t, tagSaving, tagError, onSave = { saveTags(t, it) }, onBack = { screen = tagsFrom })
                        } ?: run { screen = Screen.PLAYER }
                        Screen.ABOUT -> AboutScreen(
                            skin = current, version = BuildConfig.VERSION_NAME, indonesian = indonesian,
                            onLanguage = { indonesian = it; prefs.indonesian = it },
                            onBack = { screen = Screen.SETTINGS },
                        )
                        Screen.SYNC -> SyncScreen(current) { screen = Screen.SETTINGS }
                        Screen.SETTINGS -> SettingsScreen(
                            skin = current, tracks = tracks.orEmpty(), folder = libraryFolder,
                            onFolder = { libraryFolder = it; prefs.libraryFolder = it },
                            classic = classic, onClassic = { classic = it; prefs.classicUi = it },
                            onSkins = { skinMessage = null; skinsFrom = Screen.SETTINGS; screen = Screen.SKINS },
                            onAbout = { screen = Screen.ABOUT },
                            onSync = { SyncManager.dismiss(); screen = Screen.SYNC },
                            onBackup = { popup = Popup.Backup },
                            // Leaving settings lands on the look that is now on.
                            onBack = { screen = if (classic && settingsFrom == Screen.HOME) Screen.PLAYER else settingsFrom },
                        )
                    }
                    Popups(current)
                    (SyncManager.state as? SyncState.Ask)?.let { SyncAskDialog(current, it.plan) }
                  }
                }
            }
        }
    }

    @Composable
    private fun Popups(skin: Skin) {
        val close = { popup = null }
        when (val p = popup) {
            null -> {}
            is Popup.TrackMenu -> SkinDialog(skin, p.track.title, close) {
                DialogText(skin, listOf(p.track.artist, formatSize(p.track.sizeBytes), p.track.folder.trimEnd('/')).filter { it.isNotBlank() }.joinToString(" · "), 0.7f)
                val fav = p.track.id in favorites
                MenuLine(skin, if (fav) tr("★ Remove from favorites", "★ Hapus dari favorit") else tr("☆ Add to favorites", "☆ Tambah ke favorit"),
                    { popup = null; toggleFavorite(p.track) })
                MenuLine(skin, tr("Add to playlist", "Tambah ke playlist"), { popup = Popup.AddTo(p.track) })
                MenuLine(skin, tr("Edit tags & cover", "Edit tag & cover"), { popup = null; openTags(p.track, screen) })
                MenuLine(skin, tr("Delete from phone", "Hapus dari HP"), {
                    if (Build.VERSION.SDK_INT >= 30) { popup = null; deleteTrack(p.track) } else popup = Popup.ConfirmDelete(p.track)
                }, sub = tr("Frees ${formatSize(p.track.sizeBytes)}", "Mengosongkan ${formatSize(p.track.sizeBytes)}"))
            }
            is Popup.AddTo -> {
                var naming by rememberSaveable { mutableStateOf(false) }
                if (naming) NameDialog(skin, tr("New playlist", "Playlist baru"), close) { name ->
                    savePlaylists(playlists + Playlist(PlaylistStore.newId(), name, listOf(p.track.toItem())))
                    toast(if (indonesian) "Ditambahkan ke $name" else "Added to $name"); popup = null
                } else SkinDialog(skin, tr("Add to playlist", "Tambah ke playlist"), close) {
                    playlists.forEach { pl ->
                        MenuLine(skin, pl.name, {
                            savePlaylists(playlists.map { if (it.id == pl.id) it.copy(items = it.items + p.track.toItem()) else it })
                            toast(if (indonesian) "Ditambahkan ke ${pl.name}" else "Added to ${pl.name}"); popup = null
                        }, sub = tr("${pl.items.size} songs", "${pl.items.size} lagu"))
                    }
                    DialogKey(skin, tr("New playlist…", "Playlist baru…"), { naming = true })
                }
            }
            is Popup.ConfirmDelete -> SkinDialog(skin, tr("Delete this song?", "Hapus lagu ini?"), close) {
                DialogText(skin, tr("\"${p.track.title}\" (${formatSize(p.track.sizeBytes)}) is deleted from your phone. This can't be undone.",
                    "\"${p.track.title}\" (${formatSize(p.track.sizeBytes)}) dihapus dari HP. Tidak bisa dibatalkan."))
                DialogKeys(skin, tr("Cancel", "Batal"), tr("Delete", "Hapus"), close) { popup = null; deleteTrack(p.track) }
            }
            Popup.NeedRomaLyrics -> SkinDialog(skin, tr("Lyrics come from RomaLyrics", "Lirik dari RomaLyrics"), close) {
                DialogText(skin, if (lyrics.status == LyricsStatus.NEEDS_UPDATE) tr(
                    "Your RomaLyrics is too old to share lyrics. Update it, then turn lyrics on here.",
                    "Versi RomaLyrics Anda belum bisa berbagi lirik. Perbarui dulu, lalu nyalakan lirik di sini.")
                else tr(
                    "Synced lyrics with romanization (Korean, Japanese, Chinese, Arabic) are shown by Sandy Mind's RomaLyrics app. Install it to see lyrics here.",
                    "Lirik tersinkron dengan romanisasi (Korea, Jepang, Tionghoa, Arab) disediakan aplikasi RomaLyrics dari Sandy Mind. Pasang dulu agar lirik tampil di sini."))
                DialogKeys(skin, tr("Close", "Tutup"), if (lyrics.status == LyricsStatus.NEEDS_UPDATE) tr("Update", "Perbarui") else tr("Get RomaLyrics", "Pasang RomaLyrics"), close) {
                    popup = null; lyrics.openStore(this@MainActivity)
                }
            }
            Popup.Backup -> BackupDialog(skin, hasPermission, onRestored = { loadSaved(); reloadLibrary() }, onClose = close)
            Popup.NeedMediaTools -> SkinDialog(skin, "MediaTools", close) {
                DialogText(skin, tr(
                    "Importing Spotify / YouTube Music playlists and downloading songs use Sandy Mind's MediaTools app (version with playlist support). Songs it downloads land in Music/MediaTools and show up here by themselves.",
                    "Impor playlist Spotify / YouTube Music dan unduh lagu memakai aplikasi MediaTools dari Sandy Mind (versi yang mendukung playlist). Lagu yang diunduh masuk ke Music/MediaTools dan otomatis tampil di sini."))
                DialogKeys(skin, tr("Close", "Tutup"), tr("Get MediaTools", "Ambil MediaTools"), close) {
                    popup = null
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MEDIATOOLS_URL))) }
                }
            }
        }
    }

    /** Plays [list] from [i]; [name] is the playlist it comes from, for the swipe-up list on Play. */
    private fun playFrom(list: List<Track>, i: Int, name: String? = null) {
        queueName = name
        player?.play(list, i)
    }

    private fun playPlaylist(p: Playlist) {
        val found = PlaylistMatcher(tracks.orEmpty()).let { m -> p.items.mapNotNull { m.find(it) } }
        if (found.isEmpty()) toast(if (indonesian) "Tidak ada lagu playlist ini di HP." else "None of these songs are on this phone.")
        else playFrom(found, 0, p.name)
    }

    private fun playlistActions() = PlaylistActions(
        create = { name, items ->
            val p = Playlist(PlaylistStore.newId(), name, items)
            savePlaylists(playlists + p); openPlaylist = p.id
        },
        delete = { p -> savePlaylists(playlists.filter { it.id != p.id }) },
        add = { p, t -> savePlaylists(playlists.map { if (it.id == p.id) it.copy(items = it.items + t.toItem()) else it }) },
        removeItem = { p, i -> savePlaylists(playlists.map { if (it.id == p.id) it.copy(items = it.items.filterIndexed { j, _ -> j != i }) else it }) },
        // Like the library, playing stays on the list.
        play = { list, i -> if (list.isNotEmpty()) playFrom(list, i.coerceAtLeast(0), playlists.firstOrNull { it.id == openPlaylist }?.name) },
        toggle = { player?.toggle() },
        // Like downloading, importing goes through MediaTools: the Play build shows neither.
        importLink = if (BuildConfig.DOWNLOADS && mediaToolsCanImport) { link ->
            pendingImportLink = link
            runCatching { importRequest.launch(MediaToolsLink.readPlaylistIntent(link)) }.onFailure { popup = Popup.NeedMediaTools }
        } else null,
        download = if (BuildConfig.DOWNLOADS && mediaToolsCanImport) { items ->
            runCatching { startActivity(MediaToolsLink.downloadIntent(items)) }.onFailure { popup = Popup.NeedMediaTools }
        } else null,
        // The Play build never points at MediaTools.
        needMediaTools = if (BuildConfig.DOWNLOADS) ({ popup = Popup.NeedMediaTools }) else null,
    )

    private fun Track.toItem() = PlaylistItem(title, artist, id)

    private fun currentTrack(): Track? = player?.mediaId?.let { id -> tracks?.firstOrNull { it.uri.toString() == id } }

    private fun toggleFavorite(t: Track) {
        val on = t.id !in favorites
        favorites = if (on) favorites + t.id else favorites - t.id
        prefs.favorites = favorites
        toast(if (on) (if (indonesian) "★ Ditambahkan ke favorit" else "★ Added to favorites")
        else (if (indonesian) "Dihapus dari favorit" else "Removed from favorites"))
    }

    private fun savePlaylists(list: List<Playlist>) {
        playlists = list
        lifecycleScope.launch(Dispatchers.IO) { runCatching { playlistStore.save(list) } }
    }

    private fun cycleLyrics() {
        if (!lyrics.available) { lyrics.refreshInstall() }
        if (!lyrics.available) { popup = Popup.NeedRomaLyrics; return }
        lyricsMode = lyricsMode.next()
        prefs.lyricsMode = lyricsMode
    }

    private fun deleteTrack(t: Track) {
        if (Build.VERSION.SDK_INT >= 30) {
            pendingDelete = t
            val pi = MediaStore.createDeleteRequest(contentResolver, listOf(t.uri))
            deleteRequest.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else try {
            if (contentResolver.delete(t.uri, null, null) > 0) onDeleted(t)
        } catch (e: RecoverableSecurityException) {
            pendingDelete = t
            deleteRequest.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
        }
    }

    private fun onDeleted(t: Track) {
        player?.removeById(t.uri.toString())
        tracks = tracks?.filter { it.id != t.id }
        toast(if (indonesian) "Dihapus: ${t.title} (${formatSize(t.sizeBytes)})" else "Deleted: ${t.title} (${formatSize(t.sizeBytes)})")
        reloadLibrary()
    }

    /** Full screen hides the system bars and keeps the screen on; leaving it undoes both. */
    private fun applyFullscreen(on: Boolean) {
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        if (on) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            ctl.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            // The device-style body is drawn for portrait; only full screen turns sideways.
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    private fun rotate() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    override fun onStart() {
        super.onStart()
        SyncManager.setActive("ui", true)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        lifecycleScope.launch {
            val c = runCatching { MediaController.Builder(this@MainActivity, token).buildAsync().await() }.getOrNull() ?: return@launch
            controller = c
            player = PlayerUi(c)
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        hasPermission = granted(audioPermission)
        lyrics.refreshInstall()
        mediaToolsCanImport = MediaToolsLink.canImport(this)
        reloadLibrary() // picks up songs MediaTools downloaded meanwhile
    }

    override fun onPause() {
        resumed = false
        CastState.eqVisible = false // drawing stops with the screen, so don't wait for it
        super.onPause()
    }

    override fun onStop() {
        SyncManager.setActive("ui", false)
        player?.release(); player = null
        controller?.release(); controller = null
        super.onStop()
    }

    /** Playlists, favorites and settings as stored; again after restoring a backup. */
    private fun loadSaved() {
        eqOverride = prefs.eqOverride
        indonesian = prefs.indonesian
        lyricsMode = prefs.lyricsMode
        playlists = playlistStore.load()
        favorites = prefs.favorites
        addFolder = prefs.addFolder
        classic = prefs.classicUi
        songSort = prefs.songSort
        playlistSort = prefs.playlistSort
        artMode = prefs.artMode
        artLyrics = prefs.artLyrics
        libraryFolder = prefs.libraryFolder
        loadSkins()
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

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val MEDIATOOLS_URL = "https://github.com/sandymind/mediatools-android/releases"
    }
}
