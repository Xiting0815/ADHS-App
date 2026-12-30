package de.stressapp.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import de.stressapp.domain.Sense

/** Linien-Symbole aus dem freigegebenen Entwurf. */
object Icons {
    val Home = line("M4 11l8-7 8 7v9h-5v-6H9v6H4z")
    val Diary = line("M6 3h11a2 2 0 0 1 2 2v16H7a2 2 0 0 1-2-2V4a1 1 0 0 1 1-1zM9 8h6M9 12h6")
    val Skills = line("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0-19 0M10 8.500l6 3.500-6 3.500z")
    val Week = line("M4 20v-7h4v7zM10 20V4h4v16zM16 20v-11h4v11z")
    val Options = line("M4 7h9M17 7h3M4 17h3M11 17h9M13 7a2 2 0 1 0 4 0a2 2 0 1 0-4 0M7 17a2 2 0 1 0 4 0a2 2 0 1 0-4 0")
    val Close = line("M6 6l12 12M18 6L6 18")
    val Pen = line("M4 20l1-4L16 5l3 3L8 19zM14 7l3 3")
    val Mic = line("M9 6a3 3 0 0 1 6 0v5a3 3 0 0 1-6 0zM5.500 11a6.500 6.500 0 0 0 13 0M12 17.500V21M8.500 21h7")
    val Play = line("M8 5l11 7-11 7z")
    val Arrow = line("M4 12h15M13 6l6 6-6 6")
    val Moon = line("M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5z")
    val Search = line("M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0M16 16l5 5")
    val Bell = line("M6 17V11a6 6 0 0 1 12 0v6l1.500 1.500h-15zM10 21h4")
    val Link = line("M4 12h6M14 12h6M10 12a2 2 0 1 0 4 0a2 2 0 1 0-4 0M2 12h.01M22 12h.01")
    val Lock = line("M6 11h12v9H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3")
    val Trash = line("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13")
    val HomeFilled = line("M4 11l8-7 8 7v9h-5v-6H9v6H4z", filled = true)
    val WeekFilled = line("M4 20v-7h4v7zM10 20V4h4v16zM16 20v-11h4v11z", filled = true)
    val Back = line("M15 5l-7 7 7 7")
    val Right = line("M9 5l7 7-7 7")
    val Check = line("M5 12l5 5 9-10")
    val Up = line("M6 15l6-6 6 6")
    val Down = line("M6 9l6 6 6-6")
    val Sound = line("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5zM15.5 9a4.5 4.5 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11")
    val Mute = line("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5zM16 9.5l5 5M21 9.5l-5 5")
    val moods = listOf("M8 16.5q4-4 8 0", "M8 16q4-2 8 0", "M8 15.5h8", "M8 15q4 2 8 0", "M8 14.5q4 4 8 0")
        .map { line("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0 -19 0M9 9.5v.5M15 9.5v.5$it") }

    val Box = line("M3 8l9-4 9 4v9l-9 4-9-4zM3 8l9 4 9-4M12 12v9")
    private val nose = line("M13 3v7l4 6a2.5 2.5 0 0 1-2.500 3.500q-1.500 1.500-3.500 1.500t-3.500-2M8.500 16h.01")
    private val cup = line("M5 9h11v6a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM16 11h2a2.500 2.500 0 0 1 0 5h-2M8 3v3M12 3v3")

    fun sense(sense: Sense): ImageVector = when (sense) {
        Sense.TOUCH -> skill("muskeln")
        Sense.SMELL -> nose
        Sense.TASTE -> cup
        Sense.HEAR -> Sound
        Sense.SEE -> skill("fuenf-sinne")
    }

    private val skills = mapOf(
        "kaltes-wasser" to line("M12 3c4 5 6 8 6 11a6 6 0 0 1-12 0c0-3 2-6 6-11z"),
        "muskeln" to line("M7 12V7.500a1.500 1.500 0 0 1 3 0V11V5.500a1.500 1.500 0 0 1 3 0V11V7a1.500 1.500 0 0 1 3 0v8a6 6 0 0 1-6 6c-3 0-4-1-6-5l-1-2a1.500 1.500 0 0 1 2.600-1.500z"),
        "fuenf-sinne" to line("M2 12c3-5 6-7 10-7s7 2 10 7c-3 5-6 7-10 7s-7-2-10-7zM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0"),
        "bewegen" to line("M14 4.500a1.500 1.500 0 1 0 3 0a1.500 1.500 0 1 0-3 0M8 9l4-2 3 3 4 1M13 8l-2 6 4 2v5M11 14l-3 5H4"),
        "stop" to line("M8 3h8l5 5v8l-5 5H8l-5-5V8zM8 12h8"),
        "ausatmen" to line("M3 9h10a3 3 0 1 0-3-3M3 14h14a3 3 0 1 1-3 3M3 19h6"),
        "gefuehl-benennen" to line("M4 4h8l8 8-8 8-8-8zM8.500 8.500h.01"),
        "fakten-pruefen" to line("M12 4v16M8 20h8M5 7h14M5 7l-3 6h6zM19 7l-3 6h6z"),
        "wahrnehmen" to line("M7 10a5 5 0 0 1 10 0c0 4-4 4-4 8a3 3 0 0 1-5 1.500M10 10a2 2 0 0 1 4 0"),
        "traumreise" to line("M9 8a3 3 0 1 0 6 0a3 3 0 1 0-6 0M2 15c2.500 0 2.500 2 5 2s2.500-2 5-2 2.500 2 5 2 2.500-2 5-2M5 21c2 0 2-1 3.500-1s1.500 1 3.500 1 2-1 3.500-1 1.500 1 3.500 1"),
        "nicht-bewerten" to line("M4 5h16v11H11l-5 4v-4H4z"),
    )

    fun skill(id: String): ImageVector = skills.getValue(id)

    private fun line(path: String, filled: Boolean = false): ImageVector = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = if (filled) SolidColor(Color.Black) else null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .build()
}
