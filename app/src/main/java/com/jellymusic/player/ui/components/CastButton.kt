package com.jellymusic.player.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.DrawableCompat
import androidx.mediarouter.R as MediaRouterR
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory

/** The standard Cast button - tapping it opens Google's own device picker
 * dialog (discovery, connection, disconnection all handled by the SDK, no
 * app-side device list to build or maintain). Only rendered when
 * [visible] is true - callers should gate that on Cast actually being
 * available on the device (see CastManager.isAvailable), since showing a
 * broken button on devices without usable Play Services would be worse
 * than not showing one at all.
 *
 * Deliberately NOT hiding this when no Cast devices are found (Cast's own
 * default is to show it disabled/inert in that case, not hidden) - this
 * makes it possible to tell, just by whether the button shows up at all,
 * whether a given issue is "button broken" versus "no devices found",
 * rather than conflating both into "nothing shows". Revisit once discovery
 * is confirmed reliably working.
 *
 * Uses the app's own theme directly (no ContextThemeWrapper) - the
 * device-picker dialog this button opens also uses the app's own Activity
 * theme, not anything scoped to just this button, so both need to resolve
 * the same theme attributes (see themes.xml) rather than risking the two
 * drifting out of sync again.
 *
 * The icon's own color is tinted to match [LocalContentColor] (the same
 * color the surrounding Compose icons - e.g. the "close" button right
 * next to this one - use by default). A first attempt at this used
 * setImageTintList() directly (relying on MediaRouteButton extending
 * AppCompatImageView since mediarouter 1.7.0) and was reverted: it failed
 * to compile with "Unresolved reference 'imageTintList'" in a real build,
 * apparently because another dependency (the Cast SDK is a suspect)
 * forces a different, older mediarouter version to actually win Gradle's
 * dependency resolution, despite this app declaring 1.7.0 explicitly.
 *
 * This version instead queries the button's own default icon drawable
 * (externalRouteEnabledDrawable, the same state-list drawable
 * MediaRouteButton's own constructor uses internally - a state for each
 * of "connected"/"connecting"/"disconnected") directly via the
 * mediarouter library's own public styleable resources, tints a wrapped
 * copy of it, and sets it back via setRemoteIndicatorDrawable() - a
 * public method that has existed essentially unchanged since the
 * earliest (pre-AndroidX) versions of this widget, confirmed against the
 * library's own source code. Deliberately not dependent on any specific
 * version's class hierarchy, unlike the reverted first attempt. */
/** Switch for the whole Chromecast UI. It was off while development was paused (see TODO.md,
 * "Chromecast reliability"); back on in 1.32.29, with the button in the player's bottom row. */
const val CAST_UI_ENABLED = true

@Composable
fun CastButton(modifier: Modifier = Modifier, visible: Boolean = true) {
    if (!visible) return
    val contentColor = LocalContentColor.current
    AndroidView(
        modifier = modifier,
        factory = { context ->
            MediaRouteButton(context).apply {
                CastButtonFactory.setUpMediaRouteButton(context, this)
            }
        },
        update = { button ->
            val attrs = button.context.obtainStyledAttributes(
                null,
                MediaRouterR.styleable.MediaRouteButton,
                MediaRouterR.attr.mediaRouteButtonStyle,
                0,
            )
            val originalDrawable = attrs.getDrawable(MediaRouterR.styleable.MediaRouteButton_externalRouteEnabledDrawable)
            attrs.recycle()
            if (originalDrawable != null) {
                val tinted = DrawableCompat.wrap(originalDrawable.mutate())
                DrawableCompat.setTint(tinted, contentColor.toArgb())
                button.setRemoteIndicatorDrawable(tinted)
            }
        },
    )
}
