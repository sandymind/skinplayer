package id.my.sandymind.skinplayer.playback

/**
 * The full queue while casting. A Cast device names only the previous, current and next song and
 * reports the rest without an id, so its list alone would shrink the saved queue to three songs.
 * Every entry keeps its own key on the device, which stays the same when others are removed.
 */
class CastQueue<T>(private val idOf: (T) -> String) {
    private var sent: List<T> = emptyList()
    private val added = ArrayList<T>()
    private val byKey = HashMap<Any, T>()

    /** The list just handed to the device. */
    fun set(items: List<T>) {
        sent = items
        added.clear()
        byKey.clear()
    }

    /** Songs put into the running list, such as one whose tags were edited. */
    fun add(items: List<T>) { added += items }

    /** The device's list as full items; null when it is empty or holds something unknown. [reported]: key to id, "" if not named. */
    fun resolve(reported: List<Pair<Any, String>>): List<T>? {
        if (reported.isEmpty()) return null
        val isSentList = reported.size == sent.size && reported.indices.all { i ->
            reported[i].second.isEmpty() || reported[i].second == idOf(sent[i])
        } && reported.any { it.second.isNotEmpty() }
        if (isSentList) reported.forEachIndexed { i, (key, _) -> byKey[key] = sent[i] }
        else reported.forEach { (key, id) ->
            if (id.isNotEmpty() && key !in byKey) (added.lastOrNull { idOf(it) == id } ?: sent.firstOrNull { idOf(it) == id })?.let { byKey[key] = it }
        }
        return reported.map { (key, _) -> byKey[key] ?: return null }
    }
}
