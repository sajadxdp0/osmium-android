package com.sajadxdp.osmium

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Osmium's hand-drawn 24dp outline icons.
 *
 * Every path uses the same round caps, round joins and optical stroke weight so
 * the set stays consistent when tinted by Material 3 components.
 */
object OsmiumIcons {
    val Back: ImageVector = icon("Back", autoMirror = true) {
        stroke("M19.5,12H4.5 M11,6L5,12L11,18")
    }

    val Forward: ImageVector = icon("Forward", autoMirror = true) {
        stroke("M4.5,12H19.5 M13,6L19,12L13,18")
    }

    val Home: ImageVector = icon("Home") {
        stroke("M3.5,10.5L12,3.5L20.5,10.5 M5.5,9V20.5H18.5V9 M9.5,20.5V14H14.5V20.5")
    }

    val Tabs: ImageVector = icon("Tabs") {
        stroke("M8.5,5.5H5.5A2,2 0,0 0,3.5,7.5V19A1.5,1.5 0,0 0,5,20.5H17A1.5,1.5 0,0 0,18.5,19V16 M8,3.5H18.5A2.5,2.5 0,0 1,21,6V16")
    }

    val Add: ImageVector = icon("Add") {
        stroke("M12,4.5V19.5 M4.5,12H19.5")
    }

    val Search: ImageVector = icon("Search") {
        stroke("M10.75,4A6.75,6.75 0,1 1,10.75,17.5A6.75,6.75 0,1 1,10.75,4Z M15.25,15.25L20.5,20.5")
    }

    val Close: ImageVector = icon("Close") {
        stroke("M5.5,5.5L18.5,18.5 M18.5,5.5L5.5,18.5")
    }

    val Menu: ImageVector = icon("Menu") {
        stroke("M4,7H20 M4,12H20 M4,17H20")
    }

    val Lock: ImageVector = icon("Lock") {
        stroke("M6.5,10.5H17.5A1.5,1.5 0,0 1,19,12V20A1.5,1.5 0,0 1,17.5,21.5H6.5A1.5,1.5 0,0 1,5,20V12A1.5,1.5 0,0 1,6.5,10.5Z M8.5,10.5V7.5A3.5,3.5 0,0 1,15.5,7.5V10.5 M12,14.5V17.5")
    }

    val Shield: ImageVector = icon("Shield") {
        stroke("M12,3.5L19,6.5V11.5C19,16 15.8,19.1 12,20.5C8.2,19.1 5,16 5,11.5V6.5Z M8.8,11.8L11.2,14.2L15.5,9.8")
    }

    val Reload: ImageVector = icon("Reload") {
        stroke("M19.5,11A7.8,7.8 0,1 1,17.5,6.5 M20,4.5V10.5H14")
    }

    val Stop: ImageVector = icon("Stop") {
        stroke("M6.5,6.5H17.5A1.5,1.5 0,0 1,19,8V16A1.5,1.5 0,0 1,17.5,17.5H6.5A1.5,1.5 0,0 1,5,16V8A1.5,1.5 0,0 1,6.5,6.5Z")
    }

    val Bookmark: ImageVector = icon("Bookmark") {
        stroke("M7,4.5H17A1.5,1.5 0,0 1,18.5,6V20L12,16.5L5.5,20V6A1.5,1.5 0,0 1,7,4.5Z")
    }

    val BookmarkFilled: ImageVector = icon("BookmarkFilled") {
        fill("M7,4.5H17A1.5,1.5 0,0 1,18.5,6V20L12,16.5L5.5,20V6A1.5,1.5 0,0 1,7,4.5Z")
    }

    val Share: ImageVector = icon("Share") {
        stroke("M18,3A2.5,2.5 0,1 1,18,8A2.5,2.5 0,1 1,18,3Z M6,9.5A2.5,2.5 0,1 1,6,14.5A2.5,2.5 0,1 1,6,9.5Z M18,16A2.5,2.5 0,1 1,18,21A2.5,2.5 0,1 1,18,16Z M15.8,6.7L8.2,10.8 M8.2,13.2L15.8,17.3")
    }

    val History: ImageVector = icon("History") {
        stroke("M19.7,11.5A8,8 0,1 1,18.3,7 M20,4V8.5H15.5 M12,7V12L15.5,14")
    }

    val Settings: ImageVector = icon("Settings") {
        stroke("M4,7H9 M13,7H20 M4,17H11 M15,17H20 M11,4.5A2.5,2.5 0,1 1,11,9.5A2.5,2.5 0,1 1,11,4.5Z M13,14.5A2.5,2.5 0,1 1,13,19.5A2.5,2.5 0,1 1,13,14.5Z")
    }

    val Info: ImageVector = icon("Info") {
        stroke("M12,3.5A8.5,8.5 0,1 1,12,20.5A8.5,8.5 0,1 1,12,3.5Z M12,11V16.5 M12,7.5H12.01")
    }

    val Trash: ImageVector = icon("Trash") {
        stroke("M4.5,7H19.5 M9,7V5A1.5,1.5 0,0 1,10.5,3.5H13.5A1.5,1.5 0,0 1,15,5V7 M6.5,7L7.5,20.5H16.5L17.5,7 M10,11V16.5 M14,11V16.5")
    }

    val Check: ImageVector = icon("Check") {
        stroke("M4.5,12.5L9.5,17.5L19.5,7.5")
    }

    val Update: ImageVector = icon("Update") {
        stroke("M19.5,11A7.8,7.8 0,1 1,17.5,6.5 M20,4.5V10.5H14 M8.5,11.5L11,14L15.5,9.5")
    }

    val Code: ImageVector = icon("Code") {
        stroke("M8.5,6.5L3,12L8.5,17.5 M15.5,6.5L21,12L15.5,17.5 M13.5,4.5L10.5,19.5")
    }

    val Article: ImageVector = icon("Article") {
        stroke("M6.5,3.5H14.5L19.5,8.5V20.5H6.5A1.5,1.5 0,0 1,5,19V5A1.5,1.5 0,0 1,6.5,3.5Z M14.5,3.5V8.5H19.5 M8.5,12.5H16.5 M8.5,16.5H16.5")
    }

    val Desktop: ImageVector = icon("Desktop") {
        stroke("M3.5,5.5H20.5A1,1 0,0 1,21.5,6.5V16.5A1,1 0,0 1,20.5,17.5H3.5A1,1 0,0 1,2.5,16.5V6.5A1,1 0,0 1,3.5,5.5Z M12,17.5V20.5 M8,20.5H16")
    }

    val Mobile: ImageVector = icon("Mobile") {
        stroke("M7,3.5H17A1.5,1.5 0,0 1,18.5,5V19A1.5,1.5 0,0 1,17,20.5H7A1.5,1.5 0,0 1,5.5,19V5A1.5,1.5 0,0 1,7,3.5Z M10,17.5H14")
    }

    val Find: ImageVector = icon("Find") {
        stroke("M10.75,4A6.75,6.75 0,1 1,10.75,17.5A6.75,6.75 0,1 1,10.75,4Z M15.25,15.25L20.5,20.5 M7.75,10.75H13.75 M10.75,7.75V13.75")
    }

    val Copy: ImageVector = icon("Copy") {
        stroke("M15.5,5V4.5A1.5,1.5 0,0 0,14,3H5A1.5,1.5 0,0 0,3.5,4.5V17A1.5,1.5 0,0 0,5,18.5H4 M8,8H19A1.5,1.5 0,0 1,20.5,9.5V20A1.5,1.5 0,0 1,19,21.5H8A1.5,1.5 0,0 1,6.5,20V9.5A1.5,1.5 0,0 1,8,8Z")
    }

    val External: ImageVector = icon("External", autoMirror = true) {
        stroke("M13.5,4.5H19.5V10.5 M19,5L11.5,12.5 M17.5,13.5V19A1.5,1.5 0,0 1,16,20.5H5A1.5,1.5 0,0 1,3.5,19V8A1.5,1.5 0,0 1,5,6.5H10.5")
    }

    val ChevronRight: ImageVector = icon("ChevronRight", autoMirror = true) {
        stroke("M8.75,5.5L15.25,12L8.75,18.5")
    }

    val ChevronDown: ImageVector = icon("ChevronDown") {
        stroke("M5.5,8.75L12,15.25L18.5,8.75")
    }

    val Download: ImageVector = icon("Download") {
        stroke("M12,3.5V15 M7.5,10.5L12,15L16.5,10.5 M4.5,16.5V19A1.5,1.5 0,0 0,6,20.5H18A1.5,1.5 0,0 0,19.5,19V16.5")
    }

    val Globe: ImageVector = icon("Globe") {
        stroke("M20.5,12A8.5,8.5 0,1 1,3.5,12A8.5,8.5 0,1 1,20.5,12Z M12,3.5C7,3.5 7,20.5 12,20.5 M12,3.5C17,3.5 17,20.5 12,20.5 M4.1,9H19.9 M4.1,15H19.9")
    }

    private fun icon(
        name: String,
        autoMirror: Boolean = false,
        content: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply(content).build()

    private fun ImageVector.Builder.stroke(pathData: String, strokeWidth: Float = 1.8f) {
        addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun ImageVector.Builder.fill(pathData: String) {
        addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = SolidColor(Color.Black),
        )
    }
}
