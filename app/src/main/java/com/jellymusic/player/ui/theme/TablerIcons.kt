package com.jellymusic.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The app's icons: Tabler Icons (MIT licence, see licenses/Tabler-Icons-MIT.txt),
 * the outline set (plus the filled heart for a favourite). Every icon in the
 * app comes from here, so there is a single icon style. The path data is the
 * one of the official SVG files; each icon is built on first use.
 *
 * Icons are black strokes/fills; `Icon(...)` tints them like any other icon.
 */
object Ti {
    val Heart: ImageVector by lazy { outline("Heart", "M19.5 12.572l-7.5 7.428l-7.5 -7.428a5 5 0 1 1 7.5 -6.566a5 5 0 1 1 7.5 6.572") }
    val HeartFilled: ImageVector by lazy { filled("HeartFilled", "M6.979 3.074a6 6 0 0 1 4.988 1.425l.037 .033l.034 -.03a6 6 0 0 1 4.733 -1.44l.246 .036a6 6 0 0 1 3.364 10.008l-.18 .185l-.048 .041l-7.45 7.379a1 1 0 0 1 -1.313 .082l-.094 -.082l-7.493 -7.422a6 6 0 0 1 3.176 -10.215z") }
    val ArrowLeft: ImageVector by lazy { outline("ArrowLeft", "M5 12l14 0", "M5 12l6 6", "M5 12l6 -6") }
    val ArrowRight: ImageVector by lazy { outline("ArrowRight", "M5 12l14 0", "M13 18l6 -6", "M13 6l6 6") }
    val ChevronRight: ImageVector by lazy { outline("ChevronRight", "M9 6l6 6l-6 6") }
    val ChevronDown: ImageVector by lazy { outline("ChevronDown", "M6 9l6 6l6 -6") }
    val CaretDown: ImageVector by lazy { outline("CaretDown", "M6 10l6 6l6 -6h-12") }
    val DotsVertical: ImageVector by lazy { outline("DotsVertical", "M12 12m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0", "M12 19m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0", "M12 5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0") }
    val Shuffle: ImageVector by lazy { outline("Shuffle", "M18 4l3 3l-3 3", "M18 20l3 -3l-3 -3", "M3 7h3a5 5 0 0 1 5 5a5 5 0 0 0 5 5h5", "M21 7h-5a4.978 4.978 0 0 0 -3 1m-4 8a4.984 4.984 0 0 1 -3 1h-3") }
    val Play: ImageVector by lazy { outline("Play", "M7 4v16l13 -8z") }
    val Pause: ImageVector by lazy { outline("Pause", "M6 5m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z", "M14 5m0 1a1 1 0 0 1 1 -1h2a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1h-2a1 1 0 0 1 -1 -1z") }
    val SkipBack: ImageVector by lazy { outline("SkipBack", "M20 5v14l-12 -7z", "M4 5l0 14") }
    val SkipForward: ImageVector by lazy { outline("SkipForward", "M4 5v14l12 -7z", "M20 5l0 14") }
    val Repeat: ImageVector by lazy { outline("Repeat", "M4 12v-3a3 3 0 0 1 3 -3h13m-3 -3l3 3l-3 3", "M20 12v3a3 3 0 0 1 -3 3h-13m3 3l-3 -3l3 -3") }
    val RepeatOnce: ImageVector by lazy { outline("RepeatOnce", "M4 12v-3a3 3 0 0 1 3 -3h13m-3 -3l3 3l-3 3", "M20 12v3a3 3 0 0 1 -3 3h-13m3 3l-3 -3l3 -3", "M11 11l1 -1v4") }
    val CloudDownload: ImageVector by lazy { outline("CloudDownload", "M19 18a3.5 3.5 0 0 0 0 -7h-1a5 4.5 0 0 0 -11 -2a4.6 4.4 0 0 0 -2.1 8.4", "M12 13l0 9", "M9 19l3 3l3 -3") }
    val CloudCheck: ImageVector by lazy { outline("CloudCheck", "M11 18.004h-4.343c-2.572 -.004 -4.657 -2.011 -4.657 -4.487c0 -2.475 2.085 -4.482 4.657 -4.482c.393 -1.762 1.794 -3.2 3.675 -3.773c1.88 -.572 3.956 -.193 5.444 1c1.488 1.19 2.162 3.007 1.77 4.769h.99c1.388 0 2.585 .82 3.138 2.007", "M15 19l2 2l4 -4") }
    val User: ImageVector by lazy { outline("User", "M8 7a4 4 0 1 0 8 0a4 4 0 0 0 -8 0", "M6 21v-2a4 4 0 0 1 4 -4h4a4 4 0 0 1 4 4v2") }
    val Trash: ImageVector by lazy { outline("Trash", "M4 7l16 0", "M10 11l0 6", "M14 11l0 6", "M5 7l1 12a2 2 0 0 0 2 2h8a2 2 0 0 0 2 -2l1 -12", "M9 7v-3a1 1 0 0 1 1 -1h4a1 1 0 0 1 1 1v3") }
    val Check: ImageVector by lazy { outline("Check", "M5 12l5 5l10 -10") }
    val FileText: ImageVector by lazy { outline("FileText", "M14 3v4a1 1 0 0 0 1 1h4", "M17 21h-10a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2h7l5 5v11a2 2 0 0 1 -2 2z", "M9 9l1 0", "M9 13l6 0", "M9 17l6 0") }
    val PlaylistAdd: ImageVector by lazy { outline("PlaylistAdd", "M19 8h-14", "M5 12h9", "M11 16h-6", "M15 16h6", "M18 13v6") }
    val PlaylistX: ImageVector by lazy { outline("PlaylistX", "M19 8h-14", "M5 12h7", "M12 16h-7", "M16 14l4 4", "M20 14l-4 4") }
    val Search: ImageVector by lazy { outline("Search", "M10 10m-7 0a7 7 0 1 0 14 0a7 7 0 1 0 -14 0", "M21 21l-6 -6") }
    val Music: ImageVector by lazy { outline("Music", "M3 17a3 3 0 1 0 6 0a3 3 0 0 0 -6 0", "M13 17a3 3 0 1 0 6 0a3 3 0 0 0 -6 0", "M9 17v-13h10v13", "M9 8h10") }
    val Lyrics: ImageVector by lazy { outline("Lyrics", "M8 9h8", "M8 13h6", "M9 18h-3a3 3 0 0 1 -3 -3v-8a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v8a3 3 0 0 1 -3 3h-3l-3 3l-3 -3z") }
    val Lock: ImageVector by lazy { outline("Lock", "M5 13a2 2 0 0 1 2 -2h10a2 2 0 0 1 2 2v6a2 2 0 0 1 -2 2h-10a2 2 0 0 1 -2 -2v-6z", "M11 16a1 1 0 1 0 2 0a1 1 0 0 0 -2 0", "M8 11v-4a4 4 0 1 1 8 0v4") }
    val World: ImageVector by lazy { outline("World", "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0", "M3.6 9h16.8", "M3.6 15h16.8", "M11.5 3a17 17 0 0 0 0 18", "M12.5 3a17 17 0 0 1 0 18") }
    val InfoCircle: ImageVector by lazy { outline("InfoCircle", "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0", "M12 9h.01", "M11 12h1v4h1") }
    val Home: ImageVector by lazy { outline("Home", "M5 12l-2 0l9 -9l9 9l-2 0", "M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2 -2v-7", "M9 21v-6a2 2 0 0 1 2 -2h2a2 2 0 0 1 2 2v6") }
    val CircleCheck: ImageVector by lazy { outline("CircleCheck", "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M9 12l2 2l4 -4") }
    val Eye: ImageVector by lazy { outline("Eye", "M10 12a2 2 0 1 0 4 0a2 2 0 0 0 -4 0", "M21 12c-2.4 4 -5.4 6 -9 6c-3.6 0 -6.6 -2 -9 -6c2.4 -4 5.4 -6 9 -6c3.6 0 6.6 2 9 6") }
    val EyeOff: ImageVector by lazy { outline("EyeOff", "M10.585 10.587a2 2 0 0 0 2.829 2.828", "M16.681 16.673a8.717 8.717 0 0 1 -4.681 1.327c-3.6 0 -6.6 -2 -9 -6c1.272 -2.12 2.712 -3.678 4.32 -4.674m2.86 -1.146a9.055 9.055 0 0 1 1.82 -.18c3.6 0 6.6 2 9 6c-.666 1.11 -1.379 2.067 -2.138 2.87", "M3 3l18 18") }
    val Database: ImageVector by lazy { outline("Database", "M12 6m-8 0a8 3 0 1 0 16 0a8 3 0 1 0 -16 0", "M4 6v6a8 3 0 0 0 16 0v-6", "M4 12v6a8 3 0 0 0 16 0v-6") }
    val Settings: ImageVector by lazy { outline("Settings", "M10.325 4.317c.426 -1.756 2.924 -1.756 3.35 0a1.724 1.724 0 0 0 2.573 1.066c1.543 -.94 3.31 .826 2.37 2.37a1.724 1.724 0 0 0 1.065 2.572c1.756 .426 1.756 2.924 0 3.35a1.724 1.724 0 0 0 -1.066 2.573c.94 1.543 -.826 3.31 -2.37 2.37a1.724 1.724 0 0 0 -2.572 1.065c-.426 1.756 -2.924 1.756 -3.35 0a1.724 1.724 0 0 0 -2.573 -1.066c-1.543 .94 -3.31 -.826 -2.37 -2.37a1.724 1.724 0 0 0 -1.065 -2.572c-1.756 -.426 -1.756 -2.924 0 -3.35a1.724 1.724 0 0 0 1.066 -2.573c-.94 -1.543 .826 -3.31 2.37 -2.37c1 .608 2.296 .07 2.572 -1.065z", "M9 12a3 3 0 1 0 6 0a3 3 0 0 0 -6 0") }
    val Palette: ImageVector by lazy { outline("Palette", "M12 21a9 9 0 0 1 0 -18c4.97 0 9 3.582 9 8c0 1.06 -.474 2.078 -1.318 2.828c-.844 .75 -1.989 1.172 -3.182 1.172h-2.5a2 2 0 0 0 -1 3.75a1.3 1.3 0 0 1 -1 2.25", "M8.5 10.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0", "M12.5 7.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0", "M16.5 10.5m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0") }
    val Library: ImageVector by lazy { outline("Library", "M7 3m0 2.667a2.667 2.667 0 0 1 2.667 -2.667h8.666a2.667 2.667 0 0 1 2.667 2.667v8.666a2.667 2.667 0 0 1 -2.667 2.667h-8.666a2.667 2.667 0 0 1 -2.667 -2.667z", "M4.012 7.26a2.005 2.005 0 0 0 -1.012 1.737v10c0 1.1 .9 2 2 2h10c.75 0 1.158 -.385 1.5 -1", "M11 7h5", "M11 10h6", "M11 13h3") }
    val AlertCircle: ImageVector by lazy { outline("AlertCircle", "M3 12a9 9 0 1 0 18 0a9 9 0 0 0 -18 0", "M12 8v4", "M12 16h.01") }
    val Server: ImageVector by lazy { outline("Server", "M3 4m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v2a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z", "M3 12m0 3a3 3 0 0 1 3 -3h12a3 3 0 0 1 3 3v2a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3z", "M7 8l0 .01", "M7 16l0 .01") }
    val Close: ImageVector by lazy { outline("Close", "M18 6l-12 12", "M6 6l12 12") }
    val Disc: ImageVector by lazy { outline("Disc", "M12 12m-9 0a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 12m-1 0a1 1 0 1 0 2 0a1 1 0 1 0 -2 0", "M7 12a5 5 0 0 1 5 -5", "M12 17a5 5 0 0 0 5 -5") }
    val Plus: ImageVector by lazy { outline("Plus", "M12 5l0 14", "M5 12l14 0") }
    val Refresh: ImageVector by lazy { outline("Refresh", "M20 11a8.1 8.1 0 0 0 -15.5 -2m-.5 -4v4h4", "M4 13a8.1 8.1 0 0 0 15.5 2m.5 4v-4h-4") }
    val Video: ImageVector by lazy { outline("Video", "M15 10l4.553 -2.276a1 1 0 0 1 1.447 .894v6.764a1 1 0 0 1 -1.447 .894l-4.553 -2.276v-4z", "M3 6m0 2a2 2 0 0 1 2 -2h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2z") }
    val Headphones: ImageVector by lazy { outline("Headphones", "M4 13m0 2a2 2 0 0 1 2 -2h1a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-1a2 2 0 0 1 -2 -2z", "M15 13m0 2a2 2 0 0 1 2 -2h1a2 2 0 0 1 2 2v3a2 2 0 0 1 -2 2h-1a2 2 0 0 1 -2 -2z", "M4 15v-3a8 8 0 0 1 16 0v3") }
    val Rotate: ImageVector by lazy { outline("Rotate", "M19.95 11a8 8 0 1 0 -.5 4m.5 5v-5h-5") }
    val RotateClockwise: ImageVector by lazy { outline("RotateClockwise", "M4.05 11a8 8 0 1 1 .5 4m-.5 5v-5h5") }
    /** Tabler ti-rewind-backward-15 (the number is part of the icon). */
    val Back15: ImageVector by lazy { outline("Back15", "M8 20h2a1 1 0 0 0 1 -1v-1a1 1 0 0 0 -1 -1h-2v-3h3", "M15 18a6 6 0 1 0 0 -12h-11", "M5 14v6", "M7 9l-3 -3l3 -3") }
    /** Tabler ti-rewind-forward-15 (the number is part of the icon). */
    val Forward15: ImageVector by lazy { outline("Forward15", "M17 9l3 -3l-3 -3", "M9 18A6 6 0 1 1 9 6h11", "M16 20h2a1 1 0 0 0 1 -1v-1a1 1 0 0 0 -1 -1h-2v-3h3", "M13 14v6") }
    val Maximize: ImageVector by lazy { outline("Maximize", "M16 4l4 0l0 4", "M14 10l6 -6", "M8 20l-4 0l0 -4", "M4 20l6 -6") }
    val Minimize: ImageVector by lazy { outline("Minimize", "M5 9l4 0l0 -4", "M3 3l6 6", "M5 15l4 0l0 4", "M3 21l6 -6", "M19 9l-4 0l0 -4", "M15 9l6 -6", "M19 15l-4 0l0 4", "M15 15l6 6") }
    // Playback speed (Tabler multiplier-1x / 1-5x / 2x).
    val Multiplier1x: ImageVector by lazy { outline("Multiplier1x", "M9 16v-8l-2 2", "M13 16l4 -4", "M17 16l-4 -4") }
    val Multiplier15x: ImageVector by lazy { outline("Multiplier15x", "M4 16v-8l-2 2", "M10 16h2a2 2 0 1 0 0 -4h-2v-4h4", "M7 16v.01", "M17 16l4 -4", "M21 16l-4 -4") }
    val Multiplier2x: ImageVector by lazy { outline("Multiplier2x", "M14 16l4 -4", "M18 16l-4 -4", "M6 10a2 2 0 1 1 4 0c0 .591 -.417 1.318 -.816 1.858l-3.184 4.143l4 0") }
    /** Drawn for this app (Tabler has no 1.25x): the same style as the multiplier icons, a little
     * narrower digits and a 1.75 stroke so that "1.25x" fits in 24 px. */
    val Multiplier125x: ImageVector by lazy {
        outline(
            "Multiplier125x", 1.75f,
            "M3.7 16v-8l-2 2", "M6.2 16v.01",
            "M8.2 10a1.5 2 0 1 1 3 0c0 .591 -.313 1.318 -.612 1.858l-2.388 4.143l3 0",
            "M13.4 16h1.5a1.5 2 0 1 0 0 -4h-1.5v-4h3",
            "M18.7 16l3.5 -3.5", "M22.2 16l-3.5 -3.5",
        )
    }
    val Queue: ImageVector by lazy { outline("Queue", "M14 17m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M17 17v-13h4", "M13 5h-10", "M3 9l10 0", "M9 13h-6") }
}

private fun outline(name: String, vararg paths: String): ImageVector = outline(name, 2f, *paths)

private fun outline(name: String, strokeWidth: Float, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

private fun filled(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(pathData = PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
        }
    }.build()
