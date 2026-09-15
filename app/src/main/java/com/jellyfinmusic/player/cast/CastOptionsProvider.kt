package com.jellyfinmusic.player.cast

import android.content.Context
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions

/** Required entry point for the Cast SDK - referenced by name from
 * AndroidManifest.xml's meta-data (the SDK finds this reflectively, so it
 * must exist at exactly that package/class path). Points at Google's
 * "Default Media Receiver" (a generic, pre-built receiver app Google hosts
 * for free) rather than a custom one - no developer console registration
 * needed, at the cost of the TV/speaker showing generic Cast styling
 * instead of the app's own branding. Revisit only if a custom receiver
 * ever becomes worth the extra setup. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions {
        val mediaOptions = CastMediaOptions.Builder().build()
        return CastOptions.Builder()
            .setReceiverApplicationId(com.google.android.gms.cast.CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .setCastMediaOptions(mediaOptions)
            .build()
    }

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}
