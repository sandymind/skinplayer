package id.my.sandymind.skinplayer.interop

import android.content.Context
import android.content.Intent
import id.my.sandymind.skinplayer.playlist.PlaylistItem

/** Talks to the MediaTools app (Sandy Mind's downloader), which saves songs in Music/MediaTools. */
object MediaToolsLink {
    const val PACKAGE = "id.my.sandymind.mediatools"
    const val ACTION_READ_PLAYLIST = "id.my.sandymind.mediatools.action.READ_PLAYLIST"
    const val ACTION_DOWNLOAD_SONGS = "id.my.sandymind.mediatools.action.DOWNLOAD_SONGS"
    const val EXTRA_NAME = "name"
    const val EXTRA_TITLES = "titles"
    const val EXTRA_ARTISTS = "artists"

    fun installed(context: Context) =
        runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

    /** MediaTools understands playlist import (older versions don't). */
    fun canImport(context: Context) =
        context.packageManager.resolveActivity(Intent(ACTION_READ_PLAYLIST).setPackage(PACKAGE), 0) != null

    fun readPlaylistIntent(link: String) =
        Intent(ACTION_READ_PLAYLIST).setPackage(PACKAGE).putExtra(Intent.EXTRA_TEXT, link)

    fun downloadIntent(items: List<PlaylistItem>) = Intent(ACTION_DOWNLOAD_SONGS).setPackage(PACKAGE)
        .putExtra(EXTRA_TITLES, items.map { it.title }.toTypedArray())
        .putExtra(EXTRA_ARTISTS, items.map { it.artist }.toTypedArray())

    /** Items from a READ_PLAYLIST result. */
    fun parseResult(data: Intent?): Pair<String, List<PlaylistItem>>? {
        val titles = data?.getStringArrayExtra(EXTRA_TITLES) ?: return null
        val artists = data.getStringArrayExtra(EXTRA_ARTISTS).orEmpty()
        val items = titles.indices.map { PlaylistItem(titles[it], artists.getOrElse(it) { "" }) }
        return (data.getStringExtra(EXTRA_NAME).orEmpty()) to items
    }
}
