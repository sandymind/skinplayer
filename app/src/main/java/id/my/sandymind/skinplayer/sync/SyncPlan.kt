package id.my.sandymind.skinplayer.sync

/**
 * A song sync has carried over: the PC file, and its place on the phone ([local], under the sync folder).
 * [mine]: it came from the phone, so sync never replaces or deletes it here.
 */
data class Sent(val size: Long, val mtime: Long, val local: String, val mine: Boolean = false)

data class LocalFile(val path: String, val size: Long, val id: Long)

data class SyncPlan(
    val add: List<RemoteFile>,
    /** Changed on the PC since they were copied; replaced in place, so favorites and statistics stay. */
    val update: List<RemoteFile>,
    /** Keys of [Sent] entries to delete: gone from the PC, and copied here by sync. Only with "exact copy". */
    val remove: List<String>,
    /** Songs only the phone has, for the PC. */
    val send: List<LocalFile> = emptyList(),
) {
    val copy get() = add + update
    val bytes get() = copy.sumOf { it.size }
    val isEmpty get() = add.isEmpty() && update.isEmpty() && remove.isEmpty() && send.isEmpty()
    val fingerprint get() = (copy.map { "${it.path}/${it.size}/${it.mtime}" } + remove + send.map { "^${it.path}/${it.size}" }).hashCode()

    companion object {
        private val AUDIO = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus")

        /**
         * [present] is every song now under the sync folder (relative path, lower case), [sent] what sync copied
         * (keyed by lower-case PC path). A song that is on the phone but was not copied by sync is left alone.
         * [mine] is the songs that may go to the PC. One that was on the PC before is not sent again: it was deleted there.
         */
        fun of(remote: List<RemoteFile>, present: Set<String>, sent: Map<String, Sent>, exact: Boolean, mine: Collection<LocalFile> = emptyList()): SyncPlan {
            val add = ArrayList<RemoteFile>()
            val update = ArrayList<RemoteFile>()
            val files = remote.distinctBy { it.path.lowercase() }
            for (f in files) {
                val s = sent[f.path.lowercase()]
                val here = (s?.local ?: f.path).lowercase() in present
                if (!here) add += f
                else if (s != null && !s.mine && (s.size != f.size || s.mtime != f.mtime)) update += f
            }
            val onPc = files.mapTo(HashSet()) { it.path.lowercase() }
            val remove = if (exact) sent.filter { (k, s) -> !s.mine && k !in onPc && s.local.lowercase() in present }.keys.toList() else emptyList()
            val known = sent.values.mapTo(HashSet()) { it.local.lowercase() }
            // The same file under another folder on the PC is not worth a second copy.
            val same = files.mapTo(HashSet()) { it.path.substringAfterLast("/").lowercase() to it.size }
            val send = mine.filter { m ->
                val key = m.path.lowercase()
                key !in onPc && key !in known && (key.substringAfterLast("/") to m.size) !in same &&
                    key.substringAfterLast(".", "") in AUDIO && m.size > 0
            }.sortedBy { it.path.lowercase() }
            return SyncPlan(add, update, remove, send)
        }
    }
}
