package com.jellymusic.player.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.VideoSize
import com.jellymusic.player.player.NowPlaying
import com.jellymusic.player.ui.components.RoundAction
import com.jellymusic.player.ui.theme.AccentGreen
import com.jellymusic.player.ui.theme.OnAccent
import com.jellymusic.player.ui.theme.Ti
import kotlinx.coroutines.delay

/** Podcast speeds the button cycles through. */
val PODCAST_SPEEDS = listOf(1f, 1.25f, 1.5f, 2f)

/** "1x", "1.25x", "2x". */
fun speedLabel(speed: Float): String =
    (if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()) + "x"

/**
 * Full screen (landscape) picture of a video episode, with the controls over
 * it. Closing it goes back to the player, which shows the picture in the
 * artwork's place; "Só áudio" turns the picture off.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun VideoScreen(
    nowPlaying: NowPlaying,
    videoSize: VideoSize,
    onAttachSurface: (SurfaceView?, SurfaceView?) -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onPoll: () -> Unit,
    speed: Float,
    onCycleSpeed: () -> Unit,
    onClose: () -> Unit,
    onAudioOnly: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val fullscreen = true
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }

    // Position / bar keep moving, once a second (it is hours long) and only while
    // the controls are on screen: nobody sees the bar otherwise.
    var controlsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(controlsVisible) {
        while (controlsVisible) {
            onPoll()
            delay(1000)
        }
    }

    // Screen stays on while the picture is shown; orientation and bars follow full screen.
    DisposableEffect(fullscreen) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (fullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    BackHandler { onClose() }

    val aspect = if (videoSize.width > 0 && videoSize.height > 0) {
        videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
    } else {
        16f / 9f
    }

    // Back / forward 15 s: taps pile up, the seek happens 1 s after the last one.
    var skipTargetMs by remember { mutableStateOf<Long?>(null) }
    fun skipBy(deltaMs: Long) {
        val end = nowPlaying.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        skipTargetMs = ((skipTargetMs ?: nowPlaying.positionMs) + deltaMs).coerceIn(0L, end)
    }
    LaunchedEffect(skipTargetMs) {
        val target = skipTargetMs ?: return@LaunchedEffect
        delay(1000)
        onSeek(target)
        onPoll()
        skipTargetMs = null
    }

    // The controls fade out after 5 s without a touch; any touch brings them back.
    var touchTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(touchTick) {
        delay(5_000)
        controlsVisible = false
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        // Only watches (never consumes): the touch still reaches what is under it.
                        awaitPointerEvent(PointerEventPass.Initial)
                        controlsVisible = true
                        touchTick++
                    }
                }
            },
    ) {
        VideoSurface(Modifier.align(Alignment.Center).aspectRatio(aspect), onAttachSurface)
        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(),
            exit = fadeOut(tween(400)),
        ) {
            val duration = nowPlaying.durationMs.coerceAtLeast(1L)
            val position = when {
                dragging -> dragValue
                skipTargetMs != null -> skipTargetMs!!.toFloat()
                else -> nowPlaying.positionMs.toFloat()
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                // Title and show, top left.
                Column(
                    Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 20.dp),
                ) {
                    Text(
                        nowPlaying.title,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (nowPlaying.artist.isNotBlank()) {
                        Text(
                            nowPlaying.artist,
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Back 15 / play / forward 15, in the middle.
                Row(
                    Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(100.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BigSkip(forward = false) { skipBy(-15_000L) }
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color.White).clickable(onClick = onTogglePlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (nowPlaying.isPlaying) Ti.Pause else Ti.Play,
                            contentDescription = "Reproduzir ou pausar",
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    BigSkip(forward = true) { skipBy(15_000L) }
                }
                // Bar, times, speed and back to the player, at the bottom.
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                ) {
                    Slider(
                        // The slider is laid out 24 dp tall (not its usual 48) so the times sit
                        // right under the bar, as in the reference.
                        modifier = Modifier.fillMaxWidth().height(24.dp).wrapContentHeight(Alignment.CenterVertically, unbounded = true),
                        value = position.coerceIn(0f, duration.toFloat()),
                        onValueChange = { dragging = true; dragValue = it },
                        onValueChangeFinished = { onSeek(dragValue.toLong()); dragging = false },
                        valueRange = 0f..duration.toFloat(),
                        // A thin line with a small round thumb.
                        thumb = { Box(Modifier.size(14.dp).background(Color.White, CircleShape)) },
                        track = { state ->
                            val fraction = if (state.valueRange.endInclusive > 0f) {
                                ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start)).coerceIn(0f, 1f)
                            } else 0f
                            Box(
                                Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f)),
                            ) {
                                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(Color.White))
                            }
                        },
                    )
                    // Times, speed and minimize on one line, all centred on it. The line is a little
                    // shorter than usual (36 dp buttons) and pulled up 6 dp so the times stay close
                    // to the bar.
                    Row(
                        Modifier.fillMaxWidth().offset(y = (-6).dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(clock(position.toLong()), fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
                        Spacer(Modifier.weight(1f))
                        Text(clock(nowPlaying.durationMs), fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f))
                        Spacer(Modifier.width(16.dp))
                        Chip(speedLabel(speed), onCycleSpeed, true)
                        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                            Icon(Ti.Minimize, contentDescription = "Sair do ecrã inteiro", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BigSkip(forward: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(56.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (forward) Ti.Forward15 else Ti.Back15,
                contentDescription = if (forward) "Avançar 15 segundos" else "Recuar 15 segundos",
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

@Composable
private fun VideoSurface(modifier: Modifier, onAttachSurface: (SurfaceView?, SurfaceView?) -> Unit) {
    AndroidView(
        modifier = modifier,
        factory = { ctx -> SurfaceView(ctx).also { onAttachSurface(it, null) } },
        onRelease = { onAttachSurface(null, it) },
    )
}

@Composable
private fun Chip(label: String, onClick: () -> Unit, light: Boolean) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (light) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (light) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
