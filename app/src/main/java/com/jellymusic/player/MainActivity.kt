package com.jellymusic.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.jellymusic.player.ui.AppViewModel
import com.jellymusic.player.ui.JellyMusicRoot

// FragmentActivity rather than ComponentActivity specifically because the
// Cast button (MediaRouteButton) requires a FragmentActivity to show its
// device-picker dialog - confirmed by a crash without this
// ("IllegalStateException: The activity must be a subclass of
// FragmentActivity"). Deliberately not AppCompatActivity: that would also
// require the app's theme to be AppCompat-based, which it isn't (this app
// is built entirely with Compose) - FragmentActivity satisfies Cast's
// requirement without that extra constraint. setContent() and
// viewModels() both still work unchanged, since they're ComponentActivity
// extensions that FragmentActivity (which extends ComponentActivity)
// inherits.
class MainActivity : FragmentActivity() {

    private val viewModel: AppViewModel by viewModels()

    // No-op callback: whether the user grants this or not, the app still
    // works fully - it only controls whether the playback/download
    // notifications are visible, never functionality.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // Also a no-op callback: if denied, Cast device discovery simply won't
    // find anything (the button stays hidden, same as if no Cast devices
    // were nearby) - the rest of the app is unaffected either way.
    private val nearbyWifiPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        requestNearbyWifiPermissionIfNeeded()
        // The launcher's long-press menu starts the app with an action; a restore after the
        // process died hands the same intent back, which must not be acted on twice.
        if (savedInstanceState == null) viewModel.onShortcut(intent?.action)
        setContent {
            JellyMusicRoot(viewModel)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.onShortcut(intent.action)
    }

    /** POST_NOTIFICATIONS must be granted at runtime (not just declared in
     * the manifest) or neither the background-playback notification nor
     * the download-progress notification will ever show. Always required
     * here since this app's minSdk (34) is already well above the API
     * level (33) that introduced this requirement - there's no older
     * Android version for this app to fall back on. */
    private fun requestNotificationPermissionIfNeeded() {
        val alreadyGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!alreadyGranted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Same requirement as POST_NOTIFICATIONS above, for a different
     * reason: since Android 13, finding "nearby devices, such as printers
     * or media casting devices" (Google's own phrasing) needs this granted
     * at runtime, not just declared in the manifest - without it,
     * Chromecast discovery silently finds nothing, which is exactly what
     * was seen before this was added (CastState stuck at
     * NO_DEVICES_AVAILABLE despite Cast devices genuinely being on the
     * network, confirmed by the official Jellyfin app finding them fine
     * from the same phone). */
    private fun requestNearbyWifiPermissionIfNeeded() {
        val alreadyGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.NEARBY_WIFI_DEVICES,
        ) == PackageManager.PERMISSION_GRANTED
        if (!alreadyGranted) {
            nearbyWifiPermissionLauncher.launch(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
    }
}
