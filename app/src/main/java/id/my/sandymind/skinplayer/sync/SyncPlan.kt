package id.my.sandymind.skinplayer.sync

/** What sync put on the phone earlier: the PC file it came from, and where it landed ([local], under the sync folder). */
data class Sent(val size: Long, val mtime: Long, val local: String)

data class SyncPlan(
    val add: List<RemoteFile>,
    /** Changed on the PC since they were copied; replaced in place, so favorites and statistics stay. */
    val update: List<RemoteFile>,
    /** Keys of [Sent] entries to delete: gone from the PC, and copied here by sync. Only with "exact copy". */
    val remove: List<String>,
) {
    val copy get() = add + update
    val bytes get() = copy.sumOf { it.size }
    val isEmpty get() = add.isEmpty() && update.isEmpty() && remove.isEmpty()
    val fingerprint get() = (copy.map { "${it.path}/${it.size}/${it.mtime}" } + remove).hashCode()

    companion object {
        /**
         * [present] is every song now under the sync folder (relative path, lower case), [sent] what sync copied
         * (keyed by lower-case PC path). A song that is on the phone but was not copied by sync is left alone.
         */
        fun of(remote: List<RemoteFile>, present: Set<String>, sent: Map<String, Sent>, exact: Boolean): SyncPlan {
            val add = ArrayList<RemoteFile>()
            val update = ArrayList<RemoteFile>()
            val files = remote.distinctBy { it.path.lowercase() }
            for (f in files) {
                val s = sent[f.path.lowercase()]
                val here = (s?.local ?: f.path).lowercase() in present
                if (!here) add += f
                else if (s != null && (s.size != f.size || s.mtime != f.mtime)) update += f
            }
            val onPc = files.mapTo(HashSet()) { it.path.lowercase() }
            val remove = if (exact) sent.filter { (k, s) -> k !in onPc && s.local.lowercase() in present }.keys.toList() else emptyList()
            return SyncPlan(add, update, remove)
        }
    }
}
