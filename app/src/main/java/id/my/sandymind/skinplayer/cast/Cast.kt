package id.my.sandymind.skinplayer.cast

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider

/** Google's ready-made receiver plays plain audio files, so no receiver app of our own is needed. */
const val CAST_RECEIVER = CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID

/** Named in the manifest; Google Cast reads its settings from here. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder().setReceiverApplicationId(CAST_RECEIVER).build()
    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** The device being cast to, for the UI; null when playing on the phone. */
object CastState {
    var device by mutableStateOf<String?>(null)
}
