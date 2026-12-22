package id.my.sandymind.skinplayer.sync

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

enum class SyncProblem { UNREACHABLE, WRONG_CODE, NO_FOLDER, NO_PERMISSION, NO_SPACE, PC_FULL, FAILED }

sealed interface SyncState {
    data object Idle : SyncState
    data object Checking : SyncState
    /** Waiting for the user's yes. */
    data class Ask(val plan: SyncPlan, val folder: String) : SyncState
    data class Running(val done: Int, val total: Int, val name: String, val fraction: Float, val sending: Boolean = false) : SyncState
    /** Everything zero: already the same. */
    data class Done(val copied: Int, val failed: Int, val removed: Int, val sent: Int = 0) : SyncState
    data class Problem(val what: SyncProblem) : SyncState
}

/**
 * Music sync with MediaTools on the PC. While the app is open or music plays, the phone keeps a
 * request waiting at the PC, so its Sync button is heard at once; otherwise it is heard on next opening.
 */
@SuppressLint("StaticFieldLeak") // application context only
object SyncManager {
    enum class Origin { PHONE, PC, AUTO }

    private const val AUTO_EVERY = 10 * 60_000L
    private lateinit var context: Context
    private lateinit var store: SyncStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val active = HashSet<String>()
    private var watch: Job? = null
    private var work: Job? = null
    private var again = false
    private var lastAuto = 0L
    private var host: String? = null

    var pc by mutableStateOf<Pc?>(null); private set
    var connected by mutableStateOf(false); private set
    var state by mutableStateOf<SyncState>(SyncState.Idle); private set
    var always by mutableStateOf(false); private set
    var exact by mutableStateOf(false); private set
    /** Songs only the phone has go to the PC too. */
    var send by mutableStateOf(true); private set
    /** Goes up when sync changed the songs on the phone. */
    var libraryVersion by mutableIntStateOf(0); private set
    val appOpen get() = "ui" in active

    fun init(c: Context) {
        if (::context.isInitialized) return
        context = c.applicationContext
        store = SyncStore(context)
        pc = store.pc(); always = store.always; exact = store.exact; send = store.send
    }

    fun chooseAlways(on: Boolean) { always = on; store.always = on }
    fun chooseExact(on: Boolean) { exact = on; store.exact = on }
    fun chooseSend(on: Boolean) { send = on; store.send = on }

    /** [who] ("ui" or "play") keeps the phone listening for the PC while [on]. */
    fun setActive(who: String, on: Boolean) {
        val changed = if (on) active.add(who) else active.remove(who)
        if (!changed) return
        // The question moves between dialog and notification with the app.
        if (who == "ui") (state as? SyncState.Ask)?.let { if (on) SyncService.clearAsk(context) else SyncService.showAsk(context, it.plan) }
        updateWatch()
    }

    fun pair(new: Pc) {
        cancel()
        store.savePc(new); store.lastPress = 0; store.declined = 0
        pc = new; host = null; connected = false; lastAuto = SystemClock.elapsedRealtime()
        watch?.cancel(); watch = null
        updateWatch()
        check(Origin.PHONE)
    }

    fun unpair() {
        cancel()
        watch?.cancel(); watch = null
        store.savePc(null)
        pc = null; host = null; connected = false; always = false; exact = false; send = true
    }

    private fun updateWatch() {
        if (pc == null || active.isEmpty()) { watch?.cancel(); watch = null; connected = false; return }
        if (watch?.isActive == true) return
        watch = scope.launch {
            var pause = 3_000L
            while (true) {
                try {
                    if (!connected) { io { it.hello() }; connected = true }
                    val pressed = io { it.waitForPress(store.lastPress) }
                    connected = true; pause = 3_000L
                    if (pressed != 0L && pressed != store.lastPress) {
                        store.lastPress = pressed
                        lastAuto = SystemClock.elapsedRealtime()
                        check(Origin.PC)
                    } else if (appOpen && (lastAuto == 0L || SystemClock.elapsedRealtime() - lastAuto > AUTO_EVERY)) {
                        lastAuto = SystemClock.elapsedRealtime()
                        check(Origin.AUTO)
                    }
                } catch (e: IOException) {
                    connected = false
                    delay(pause)
                    pause = (pause * 2).coerceAtMost(60_000L)
                }
            }
        }
    }

    /** Runs [block] against the PC, finding its address first if it is not (or no longer) known. */
    private suspend fun <T> io(block: (SyncClient) -> T): T = withContext(Dispatchers.IO) {
        val p = pc ?: throw IOException("Not paired")
        host?.let { h ->
            try { return@withContext block(SyncClient(p, h, Build.MODEL)) }
            catch (e: WrongCode) { throw e }
            catch (e: FolderMissing) { throw e }
            catch (e: PcFull) { throw e }
            catch (e: IOException) { ensureActive(); host = null }
        }
        var refused: WrongCode? = null
        for (h in p.hosts) {
            ensureActive()
            val c = SyncClient(p, h, Build.MODEL)
            val name = try { c.hello() } catch (e: WrongCode) { refused = e; continue } catch (e: IOException) { continue }
            // A code typed by hand does not carry the PC's name.
            if (name != p.name) withContext(Dispatchers.Main) { if (pc?.code == p.code) p.copy(name = name).let { pc = it; store.savePc(it) } }
            host = h
            return@withContext block(c)
        }
        SyncClient.discover(p.code, p.port)?.let { (h, port) ->
            val moved = p.copy(hosts = (listOf(h) + p.hosts).distinct().take(6), port = port)
            val name = SyncClient(moved, h, Build.MODEL).hello()
            val found = moved.copy(name = name)
            withContext(Dispatchers.Main) { if (pc?.code == p.code) { pc = found; store.savePc(found); host = h } }
            return@withContext block(SyncClient(found, h, Build.MODEL))
        }
        throw refused ?: IOException("PC not found")
    }

    /** Compares with the PC, then copies, asks, or says all is the same. */
    fun check(origin: Origin, approved: Boolean = false) {
        if (pc == null) return
        if (work?.isActive == true) { if (origin != Origin.AUTO) again = true; return }
        val quiet = origin == Origin.AUTO
        val before = state
        work = scope.launch {
            try {
                if (!quiet) state = SyncState.Checking
                if (!canRead()) throw Stop(SyncProblem.NO_PERMISSION)
                val remote = io { it.manifest() }
                val wantExact = exact; val wantSend = send && remote.accepts
                val plan = withContext(Dispatchers.IO) {
                    val here = store.present()
                    SyncPlan.of(remote.files, here.keys, store.sent(remote.id), wantExact, if (wantSend) here.values else emptyList())
                }
                connected = true
                when {
                    plan.isEmpty -> {
                        store.lastSync = System.currentTimeMillis()
                        state = if (quiet) SyncState.Idle else SyncState.Done(0, 0, 0)
                        SyncService.clearAsk(context)
                        if (origin == Origin.PC) tell("uptodate")
                    }
                    // Deleting songs is always asked, even with "always allow".
                    (approved || always) && plan.remove.isEmpty() -> copy(plan, remote.id)
                    quiet && plan.fingerprint == store.declined -> state = SyncState.Idle
                    else -> {
                        state = SyncState.Ask(plan, remote.id)
                        if (!appOpen) SyncService.showAsk(context, plan)
                        if (!quiet) tell("asking", "n" to plan.copy.size, "up" to plan.send.size)
                    }
                }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                state = if (quiet) (before as? SyncState.Ask ?: SyncState.Idle) else SyncState.Problem(problem(e))
            } finally { SyncService.finish(context, state) }
        }.also { job -> job.invokeOnCompletion { scope.launch { if (again) { again = false; check(Origin.PC) } } } }
    }

    fun accept() {
        val ask = state as? SyncState.Ask
        SyncService.clearAsk(context)
        // The app was closed since the question was asked: compare again, keeping the yes.
        if (ask == null) return check(Origin.PHONE, approved = true)
        if (work?.isActive == true) return
        work = scope.launch {
            try { copy(ask.plan, ask.folder) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state = SyncState.Problem(problem(e)) }
            finally { SyncService.finish(context, state) }
        }
    }

    fun decline() {
        SyncService.clearAsk(context)
        val plan = (state as? SyncState.Ask)?.plan ?: return
        store.declined = plan.fingerprint
        state = SyncState.Idle
        scope.launch { runCatching { tell("declined") } }
    }

    fun cancel() {
        again = false
        work?.cancel(); work = null
        SyncService.clearAsk(context)
        state = SyncState.Idle
    }

    fun dismiss() { if (state is SyncState.Done || state is SyncState.Problem) state = SyncState.Idle }

    private suspend fun copy(plan: SyncPlan, folder: String) {
        val total = plan.copy.size + plan.send.size
        state = SyncState.Running(0, total, "", 0f)
        SyncService.start(context)
        tell("running", "n" to plan.copy.size, "up" to plan.send.size)
        val lock = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "skinplayer:sync")
        lock.acquire(3 * 60 * 60_000L)
        val sent = withContext(Dispatchers.IO) { store.sent(folder) }
        var ok = 0; var failed = 0; var removed = 0; var up = 0
        try {
            val free = withContext(Dispatchers.IO) { store.freeBytes() }
            if (plan.copy.isNotEmpty() && plan.bytes + 100_000_000L > free) throw Stop(SyncProblem.NO_SPACE)
            var bytes = 0L
            val all = (plan.bytes + plan.send.sumOf { it.size }).coerceAtLeast(1)
            var lost = 0
            for ((i, f) in plan.copy.withIndex()) {
                state = SyncState.Running(i, total, f.path.substringAfterLast("/").substringBeforeLast("."), bytes.toFloat() / all)
                SyncService.progress(context)
                val key = f.path.lowercase()
                try {
                    val local = io { c ->
                        val fetch = { sink: (ByteArray, Int) -> Unit -> c.download(f) { b, n -> coroutineCheck(); sink(b, n) } }
                        val old = sent[key]
                        val id = old?.let { store.present()[it.local.lowercase()]?.id }
                        if (old != null && id != null) { store.replace(id, fetch); old.local } else store.insert(f, fetch)
                    }
                    sent[key] = Sent(f.size, f.mtime, local)
                    withContext(Dispatchers.IO) { store.saveSent(folder, sent) }
                    ok++; lost = 0
                } catch (e: CancellationException) { throw e
                } catch (e: Exception) {
                    failed++
                    // Three in a row means the PC is gone, not that a song is bad.
                    if (++lost >= 3) { failed = total - ok; break }
                }
                bytes += f.size
            }
            if (lost < 3) for ((i, f) in plan.send.withIndex()) {
                state = SyncState.Running(plan.copy.size + i, total, f.path.substringAfterLast("/").substringBeforeLast("."), bytes.toFloat() / all, true)
                SyncService.progress(context)
                try {
                    val there = io { c -> store.read(f) { song, size -> c.upload(f.path, size, song) { coroutineCheck() } } }
                    sent[there.path.lowercase()] = Sent(there.size, there.mtime, f.path, mine = true)
                    withContext(Dispatchers.IO) { store.saveSent(folder, sent) }
                    up++; lost = 0
                } catch (e: CancellationException) { throw e
                } catch (e: PcFull) { throw Stop(SyncProblem.PC_FULL)
                } catch (e: Exception) {
                    failed++
                    if (++lost >= 3) { failed = total - ok - up; break }
                }
                bytes += f.size
            }
            if (failed == 0) withContext(Dispatchers.IO) {
                val here = store.present()
                for (k in plan.remove) {
                    val id = here[sent[k]?.local?.lowercase() ?: continue]?.id ?: continue
                    if (store.delete(id)) { sent.remove(k); removed++ }
                }
                if (removed > 0) store.saveSent(folder, sent)
            }
            if (failed == 0) store.lastSync = System.currentTimeMillis()
            state = SyncState.Done(ok, failed, removed, up)
        } finally {
            if (lock.isHeld) lock.release()
            if (ok > 0 || removed > 0) libraryVersion++
        }
        tell("done", "ok" to ok, "up" to up, "fail" to failed)
    }

    /** Lets Cancel stop a song between two chunks. */
    private fun coroutineCheck() { if (work?.isActive != true) throw CancellationException() }

    private suspend fun tell(what: String, vararg more: Pair<String, Any>) {
        try { io { it.report(what, *more) } } catch (_: IOException) { }
    }

    private class Stop(val what: SyncProblem) : Exception()

    private fun problem(e: Exception) = when (e) {
        is Stop -> e.what
        is WrongCode -> SyncProblem.WRONG_CODE
        is FolderMissing -> SyncProblem.NO_FOLDER
        is IOException -> SyncProblem.UNREACHABLE
        else -> SyncProblem.FAILED
    }

    private fun canRead() = ContextCompat.checkSelfPermission(
        context, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE,
    ) == PackageManager.PERMISSION_GRANTED
}
