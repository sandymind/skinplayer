package id.my.sandymind.skinplayer.sync

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import id.my.sandymind.skinplayer.MainActivity
import id.my.sandymind.skinplayer.R
import id.my.sandymind.skinplayer.library.formatSize
import id.my.sandymind.skinplayer.ui.Prefs

/** Keeps the copy running with the app closed, and shows its notifications. The work itself is in [SyncManager]. */
class SyncService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        SyncManager.init(this)
        when (intent?.action) {
            DECLINE -> { SyncManager.decline(); clearAsk(this); if (!busy()) stopSelf(); return START_NOT_STICKY }
            CANCEL -> { SyncManager.cancel(); end(); return START_NOT_STICKY }
        }
        // Android wants the notification at once, whatever comes next.
        ServiceCompat.startForeground(this, RUNNING_ID, running(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        live = this
        if (intent?.action == ACCEPT) SyncManager.accept()
        if (!busy()) end()
        return START_NOT_STICKY
    }

    private fun busy() = SyncManager.state is SyncState.Running || SyncManager.state == SyncState.Checking

    private fun end() { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }

    // Android 15 limits this kind of service to 6 hours a day.
    override fun onTimeout(startId: Int, fgsType: Int) { SyncManager.cancel(); end() }

    override fun onDestroy() { if (live === this) live = null; super.onDestroy() }

    @SuppressLint("StaticFieldLeak") // cleared in onDestroy
    companion object {
        private const val ACCEPT = "accept"
        private const val DECLINE = "decline"
        private const val CANCEL = "cancel"
        private const val RUNNING_ID = 41
        private const val ASK_ID = 42
        private const val DONE_ID = 43
        private var live: SyncService? = null

        fun start(c: Context) {
            // From the background Android may refuse; while music plays the player keeps the app alive anyway.
            runCatching { c.startForegroundService(Intent(c, SyncService::class.java)) }
        }

        fun progress(c: Context) { if (live != null) manager(c).notify(RUNNING_ID, running(c)) }

        fun finish(c: Context, s: SyncState) {
            live?.end()
            if (SyncManager.appOpen) return
            val id = Prefs(c).indonesian
            val text = when (s) {
                is SyncState.Done -> when {
                    s.failed > 0 -> if (id) "${s.copied + s.sent} lagu disalin, ${s.failed} gagal" else "${s.copied + s.sent} songs copied, ${s.failed} failed"
                    s.sent > 0 -> if (id) "${s.copied} lagu dari PC, ${s.sent} ke PC" else "${s.copied} songs from the PC, ${s.sent} to the PC"
                    s.copied + s.removed > 0 -> if (id) "${s.copied} lagu disalin dari PC" else "${s.copied} songs copied from the PC"
                    else -> return
                }
                is SyncState.Problem -> if (id) "Sync gagal. Buka SkinPlayer untuk detailnya." else "Sync failed. Open SkinPlayer for details."
                else -> return
            }
            manager(c).notify(DONE_ID, base(c, "sync").setContentTitle(if (id) "Sync PC" else "PC sync").setContentText(text).setAutoCancel(true).build())
        }

        fun showAsk(c: Context, plan: SyncPlan) {
            val id = Prefs(c).indonesian
            val n = plan.copy.size
            val parts = listOfNotNull(
                if (n > 0) (if (id) "$n lagu, " else "$n songs, ") + formatSize(plan.bytes) else null,
                if (plan.send.isNotEmpty()) (if (id) "kirim ${plan.send.size} lagu ke PC" else "send ${plan.send.size} songs to the PC") else null,
                if (plan.remove.isNotEmpty()) (if (id) "hapus ${plan.remove.size} lagu dari HP" else "delete ${plan.remove.size} songs from the phone") else null,
            )
            manager(c).notify(ASK_ID, base(c, "ask")
                .setContentTitle(if (id) "Sync dengan ${SyncManager.pc?.name}?" else "Sync with ${SyncManager.pc?.name}?")
                .setContentText(parts.joinToString(" · ")).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(0, if (id) "Setuju" else "Allow", PendingIntent.getForegroundService(c, 1, action(c, ACCEPT), FLAGS))
                .addAction(0, if (id) "Nanti" else "Not now", PendingIntent.getService(c, 2, action(c, DECLINE), FLAGS))
                .build())
        }

        fun clearAsk(c: Context) = manager(c).cancel(ASK_ID)

        private fun running(c: Context): Notification {
            val id = Prefs(c).indonesian
            val s = SyncManager.state as? SyncState.Running
            return base(c, "sync").setOngoing(true).setOnlyAlertOnce(true)
                .setContentTitle(when {
                    s?.sending == true -> if (id) "Mengirim lagu ke PC" else "Sending songs to the PC"
                    else -> if (id) "Menyalin lagu dari PC" else "Copying songs from the PC"
                })
                .setContentText(s?.let { "${it.done + 1}/${it.total} · ${it.name}" })
                .setProgress(100, ((s?.fraction ?: 0f) * 100).toInt(), s == null)
                .addAction(0, if (id) "Batal" else "Cancel", PendingIntent.getService(c, 3, action(c, CANCEL), FLAGS))
                .build()
        }

        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private fun action(c: Context, a: String) = Intent(c, SyncService::class.java).setAction(a)
        private fun base(c: Context, channel: String) = NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_sync)
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS))

        private fun manager(c: Context): NotificationManager = c.getSystemService(NotificationManager::class.java).also { m ->
            val id = Prefs(c).indonesian
            m.createNotificationChannel(NotificationChannel("sync", if (id) "Sync PC" else "PC sync", NotificationManager.IMPORTANCE_LOW))
            m.createNotificationChannel(NotificationChannel("ask", if (id) "Permintaan sync PC" else "PC sync requests", NotificationManager.IMPORTANCE_HIGH))
        }
    }
}
