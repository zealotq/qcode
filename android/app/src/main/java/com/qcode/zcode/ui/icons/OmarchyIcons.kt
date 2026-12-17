package com.qcode.zcode.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * omarchy 皮肤的 28 个图标（Catppuccin Mocha 色板，2026-12-09）。
 * 几何单色、1.5px 细描边。由 素材/gen-skins.py 的 SVG path 转成 Compose ImageVector。
 */
object OmarchyIcons {

    val DockNewTask: ImageVector by lazy {
        ImageVector.Builder(
            name = "dock-new-task",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M6 8 Q6 5 9 5 L23 5 Q26 5 26 8 L26 18 Q26 21 23 21 L12 21 L7 25 L7 21 Q6 21 6 18 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M16 10 L16 17 M12.5 13.5 L19.5 13.5"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val DockWorkflow: ImageVector by lazy {
        ImageVector.Builder(
            name = "dock-workflow",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M13 8 L19 14 M19 18 L13 23"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6.5,5.0 L11.5,5.0 Q13.0,5.0 13.0,6.5 L13.0,9.5 Q13.0,11.0 11.5,11.0 L6.5,11.0 Q5.0,11.0 5.0,9.5 L5.0,6.5 Q5.0,5.0 6.5,5.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M20.5,13.0 L25.5,13.0 Q27.0,13.0 27.0,14.5 L27.0,17.5 Q27.0,19.0 25.5,19.0 L20.5,19.0 Q19.0,19.0 19.0,17.5 L19.0,14.5 Q19.0,13.0 20.5,13.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6.5,21.0 L11.5,21.0 Q13.0,21.0 13.0,22.5 L13.0,25.5 Q13.0,27.0 11.5,27.0 L6.5,27.0 Q5.0,27.0 5.0,25.5 L5.0,22.5 Q5.0,21.0 6.5,21.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val DockMarket: ImageVector by lazy {
        ImageVector.Builder(
            name = "dock-market",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M6 12 L8 6 L24 6 L26 12"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6 12 Q6 15 9 15 Q12 15 12 12 Q12 15 16 15 Q19 15 19 12 Q19 15 23 15 Q26 15 26 12"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M7 15 L7 26 L25 26 L25 15"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M13.0,19.0 L19.0,19.0 L19.0,26.0 L13.0,26.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val DockProjects: ImageVector by lazy {
        ImageVector.Builder(
            name = "dock-projects",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M5 9 Q5 7 7 7 L12 7 L14 9 L25 9 Q27 9 27 11 L27 24 Q27 26 25 26 L7 26 Q5 26 5 24 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M10 15 L22 15 M10 19 L18 19"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val DockSettings: ImageVector by lazy {
        ImageVector.Builder(
            name = "dock-settings",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M16 5 L16 8 M16 24 L16 27 M5 16 L8 16 M24 16 L27 16 M8.2 8.2 L10.3 10.3 M21.7 21.7 L23.8 23.8 M23.8 8.2 L21.7 10.3 M10.3 21.7 L8.2 23.8"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12.0,16.0 A4.0,4.0 0 1,0 20.0,16.0 A4.0,4.0 0 1,0 12.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val DockAccount: ImageVector by lazy {
        ImageVector.Builder(
            name = "dock-account",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M9.5 23 Q16 18 22.5 23"),
                fill = null,
                stroke = SolidColor(Color(0xFFCBA6F7)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M5.0,16.0 A11.0,11.0 0 1,0 27.0,16.0 A11.0,11.0 0 1,0 5.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCBA6F7)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12.5,13.0 A3.5,3.5 0 1,0 19.5,13.0 A3.5,3.5 0 1,0 12.5,13.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCBA6F7)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val TabChat: ImageVector by lazy {
        ImageVector.Builder(
            name = "tab-chat",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M6 8 Q6 5 9 5 L23 5 Q26 5 26 8 L26 18 Q26 21 23 21 L12 21 L7 25 L7 21 Q6 21 6 18 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M10 11 L22 11 M10 15 L18 15"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val TabPreview: ImageVector by lazy {
        ImageVector.Builder(
            name = "tab-preview",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M4 16 Q16 6 28 16 Q16 26 4 16 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12.0,16.0 A4.0,4.0 0 1,0 20.0,16.0 A4.0,4.0 0 1,0 12.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.5,16.0 A1.5,1.5 0 1,0 17.5,16.0 A1.5,1.5 0 1,0 14.5,16.0 Z"),
                fill = SolidColor(Color(0xFFF9E2AF)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val TabFiles: ImageVector by lazy {
        ImageVector.Builder(
            name = "tab-files",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M8 5 L20 5 L25 10 L25 27 L8 27 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M20 5 L20 10 L25 10"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12 15 L21 15 M12 19 L19 19"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetGeneral: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-general",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M9 12 L23 12 M9 17 L23 17 M9 22 L17 22"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.0,6.0 L24.0,6.0 Q27.0,6.0 27.0,9.0 L27.0,23.0 Q27.0,26.0 24.0,26.0 L8.0,26.0 Q5.0,26.0 5.0,23.0 L5.0,9.0 Q5.0,6.0 8.0,6.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M18.0,12.0 A2.0,2.0 0 1,0 22.0,12.0 A2.0,2.0 0 1,0 18.0,12.0 Z"),
                fill = SolidColor(Color(0xFF1E1E2E)),
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11.0,17.0 A2.0,2.0 0 1,0 15.0,17.0 A2.0,2.0 0 1,0 11.0,17.0 Z"),
                fill = SolidColor(Color(0xFF1E1E2E)),
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetAppearance: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-appearance",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M22 20 L27 25"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M9.4,14.0 A1.6,1.6 0 1,0 12.6,14.0 A1.6,1.6 0 1,0 9.4,14.0 Z"),
                fill = SolidColor(Color(0xFF89B4FA)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.4,12.0 A1.6,1.6 0 1,0 17.6,12.0 A1.6,1.6 0 1,0 14.4,12.0 Z"),
                fill = SolidColor(Color(0xFFF38BA8)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M18.4,15.0 A1.6,1.6 0 1,0 21.6,15.0 A1.6,1.6 0 1,0 18.4,15.0 Z"),
                fill = SolidColor(Color(0xFFA6E3A1)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M5.0,16.0 A10.0,8.0 0 1,0 25.0,16.0 A10.0,8.0 0 1,0 5.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetModel: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-model",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M12 9 L12 6 M16 9 L16 6 M20 9 L20 6 M12 23 L12 26 M16 23 L16 26 M20 23 L20 26 M9 12 L6 12 M9 16 L6 16 M9 20 L6 20 M23 12 L26 12 M23 16 L26 16 M23 20 L26 20"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M13 14 Q16 12 19 14 M13 18 Q16 16 19 18"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11.0,9.0 L21.0,9.0 Q23.0,9.0 23.0,11.0 L23.0,21.0 Q23.0,23.0 21.0,23.0 L11.0,23.0 Q9.0,23.0 9.0,21.0 L9.0,11.0 Q9.0,9.0 11.0,9.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetBrowser: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-browser",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M9 12 Q13 10 16 13 Q19 16 23 13 M10 17 Q14 19 17 17"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M16 23 L16 26 M11 27 L21 27"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M7.0,14.0 A9.0,9.0 0 1,0 25.0,14.0 A9.0,9.0 0 1,0 7.0,14.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetPermissions: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-permissions",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M14.5 14.5 L24 24 M20 20 L23 17 M22 22 L25 19"),
                fill = null,
                stroke = SolidColor(Color(0xFFF38BA8)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6.0,11.0 A5.0,5.0 0 1,0 16.0,11.0 A5.0,5.0 0 1,0 6.0,11.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF38BA8)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetPersonalization: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-personalization",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M18 12 L23 12 M18 16 L22 16"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M20 22 L25 27"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M9.0,7.0 L23.0,7.0 Q26.0,7.0 26.0,10.0 L26.0,22.0 Q26.0,25.0 23.0,25.0 L9.0,25.0 Q6.0,25.0 6.0,22.0 L6.0,10.0 Q6.0,7.0 9.0,7.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M9.0,13.0 A3.0,3.0 0 1,0 15.0,13.0 A3.0,3.0 0 1,0 9.0,13.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetBehavior: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-behavior",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M16 11 L16 7 M14 7 L18 7"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M20 20 L25 25"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11.5,11.0 L20.5,11.0 Q23.0,11.0 23.0,13.5 L23.0,20.5 Q23.0,23.0 20.5,23.0 L11.5,23.0 Q9.0,23.0 9.0,20.5 L9.0,13.5 Q9.0,11.0 11.5,11.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12.1,16.0 A1.4,1.4 0 1,0 14.9,16.0 A1.4,1.4 0 1,0 12.1,16.0 Z"),
                fill = SolidColor(Color(0xFF89B4FA)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M17.1,16.0 A1.4,1.4 0 1,0 19.9,16.0 A1.4,1.4 0 1,0 17.1,16.0 Z"),
                fill = SolidColor(Color(0xFF89B4FA)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetMemory: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-memory",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M16 6 Q22 6 23 12 Q24 17 20 19 L20 24 Q20 26 18 26 L14 26 Q12 26 12 24 L12 19 Q8 17 9 12 Q10 6 16 6 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M13 12 Q16 10 19 12 M13 16 Q16 14 19 16"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetSubagents: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-subagents",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M11 12 L11 9"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M22 15 L22 12.5"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.0,12.0 L14.0,12.0 Q16.0,12.0 16.0,14.0 L16.0,20.0 Q16.0,22.0 14.0,22.0 L8.0,22.0 Q6.0,22.0 6.0,20.0 L6.0,14.0 Q6.0,12.0 8.0,12.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M20.0,15.0 L24.0,15.0 Q26.0,15.0 26.0,17.0 L26.0,21.0 Q26.0,23.0 24.0,23.0 L20.0,23.0 Q18.0,23.0 18.0,21.0 L18.0,17.0 Q18.0,15.0 20.0,15.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M7.9,16.0 A1.1,1.1 0 1,0 10.1,16.0 A1.1,1.1 0 1,0 7.9,16.0 Z"),
                fill = SolidColor(Color(0xFF89B4FA)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11.9,16.0 A1.1,1.1 0 1,0 14.1,16.0 A1.1,1.1 0 1,0 11.9,16.0 Z"),
                fill = SolidColor(Color(0xFF89B4FA)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M19.5,18.5 A1.0,1.0 0 1,0 21.5,18.5 A1.0,1.0 0 1,0 19.5,18.5 Z"),
                fill = SolidColor(Color(0xFFF9E2AF)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M22.5,18.5 A1.0,1.0 0 1,0 24.5,18.5 A1.0,1.0 0 1,0 22.5,18.5 Z"),
                fill = SolidColor(Color(0xFFF9E2AF)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetPlugin: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-plugin",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M9.0,16.0 L14.0,16.0 Q16.0,16.0 16.0,18.0 L16.0,23.0 Q16.0,25.0 14.0,25.0 L9.0,25.0 Q7.0,25.0 7.0,23.0 L7.0,18.0 Q7.0,16.0 9.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M18.0,16.0 L23.0,16.0 Q25.0,16.0 25.0,18.0 L25.0,23.0 Q25.0,25.0 23.0,25.0 L18.0,25.0 Q16.0,25.0 16.0,23.0 L16.0,18.0 Q16.0,16.0 18.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF38BA8)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M13.5,7.0 L18.5,7.0 Q20.5,7.0 20.5,9.0 L20.5,14.0 Q20.5,16.0 18.5,16.0 L13.5,16.0 Q11.5,16.0 11.5,14.0 L11.5,9.0 Q11.5,7.0 13.5,7.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetMcp: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-mcp",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M8 10 Q8 8 10 8 L13 8 Q15 8 15 10 L15 13 Q15 15 17 15 L20 15 Q22 15 22 17 L22 20 Q22 22 20 22 L17 22 Q15 22 15 20 L15 17"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6.5,7.0 L8.5,7.0 Q10.0,7.0 10.0,8.5 L10.0,11.5 Q10.0,13.0 8.5,13.0 L6.5,13.0 Q5.0,13.0 5.0,11.5 L5.0,8.5 Q5.0,7.0 6.5,7.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M21.5,17.0 L23.5,17.0 Q25.0,17.0 25.0,18.5 L25.0,21.5 Q25.0,23.0 23.5,23.0 L21.5,23.0 Q20.0,23.0 20.0,21.5 L20.0,18.5 Q20.0,17.0 21.5,17.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetSkill: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-skill",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M9 23 L21 11"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M21 11 L24 8"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M22 6 L23 9 L26 10 L23 11 L22 14 L21 11 L18 10 L21 9 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14 8 L14.6 10 L16.6 10.6 L14.6 11.2 L14 13.2 L13.4 11.2 L11.4 10.6 L13.4 10 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetCommands: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-commands",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M6 11 L26 11"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M10 16 L13 19 L10 22 M15 22 L20 22"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.5,7.0 L23.5,7.0 Q26.0,7.0 26.0,9.5 L26.0,22.5 Q26.0,25.0 23.5,25.0 L8.5,25.0 Q6.0,25.0 6.0,22.5 L6.0,9.5 Q6.0,7.0 8.5,7.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.1,9.0 A0.9,0.9 0 1,0 9.9,9.0 A0.9,0.9 0 1,0 8.1,9.0 Z"),
                fill = SolidColor(Color(0xFFF38BA8)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11.1,9.0 A0.9,0.9 0 1,0 12.9,9.0 A0.9,0.9 0 1,0 11.1,9.0 Z"),
                fill = SolidColor(Color(0xFFF9E2AF)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.1,9.0 A0.9,0.9 0 1,0 15.9,9.0 A0.9,0.9 0 1,0 14.1,9.0 Z"),
                fill = SolidColor(Color(0xFFA6E3A1)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetHooks: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-hooks",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M16 10.5 L16 24 M16 24 Q16 27 12 27 Q9 27 9 24 M16 24 Q16 27 20 27 Q23 27 23 24"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11 15 L21 15"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M13.5,8.0 A2.5,2.5 0 1,0 18.5,8.0 A2.5,2.5 0 1,0 13.5,8.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetUsage: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-usage",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M7 25 L25 25"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M9 12 L14 8 L19 11 L25 6"),
                fill = null,
                stroke = SolidColor(Color(0xFFF38BA8)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M9.0,15.0 L13.0,15.0 L13.0,25.0 L9.0,25.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M15.0,10.0 L19.0,10.0 L19.0,25.0 L15.0,25.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M21.0,18.0 L25.0,18.0 L25.0,25.0 L21.0,25.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetProjects: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-projects",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M8.5,7.0 L23.5,7.0 Q25.0,7.0 25.0,8.5 L25.0,11.5 Q25.0,13.0 23.5,13.0 L8.5,13.0 Q7.0,13.0 7.0,11.5 L7.0,8.5 Q7.0,7.0 8.5,7.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.5,15.0 L23.5,15.0 Q25.0,15.0 25.0,16.5 L25.0,19.5 Q25.0,21.0 23.5,21.0 L8.5,21.0 Q7.0,21.0 7.0,19.5 L7.0,16.5 Q7.0,15.0 8.5,15.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.5,23.0 L23.5,23.0 Q25.0,23.0 25.0,24.5 L25.0,25.5 Q25.0,27.0 23.5,27.0 L8.5,27.0 Q7.0,27.0 7.0,25.5 L7.0,24.5 Q7.0,23.0 8.5,23.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.7,10.0 A1.3,1.3 0 1,0 17.3,10.0 A1.3,1.3 0 1,0 14.7,10.0 Z"),
                fill = SolidColor(Color(0xFFF38BA8)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.7,18.0 A1.3,1.3 0 1,0 17.3,18.0 A1.3,1.3 0 1,0 14.7,18.0 Z"),
                fill = SolidColor(Color(0xFFF38BA8)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.9,25.0 A1.1,1.1 0 1,0 17.1,25.0 A1.1,1.1 0 1,0 14.9,25.0 Z"),
                fill = SolidColor(Color(0xFFF38BA8)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val SetArchives: ImageVector by lazy {
        ImageVector.Builder(
            name = "set-archives",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M7 12 L7 25 Q7 27 9 27 L23 27 Q25 27 25 25 L25 12"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6 12 L26 12 L24 8 L8 8 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M13.0,16.0 L19.0,16.0 Q20.0,16.0 20.0,17.0 L20.0,20.0 Q20.0,21.0 19.0,21.0 L13.0,21.0 Q12.0,21.0 12.0,20.0 L12.0,17.0 Q12.0,16.0 13.0,16.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFCDD6F4)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val BrowserScreenshot: ImageVector by lazy {
        ImageVector.Builder(
            name = "browser-screenshot",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M11 10 L12 7 L20 7 L21 10"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M21 7 L23 8.5 L25 6"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.0,10.0 L24.0,10.0 Q27.0,10.0 27.0,13.0 L27.0,23.0 Q27.0,26.0 24.0,26.0 L8.0,26.0 Q5.0,26.0 5.0,23.0 L5.0,13.0 Q5.0,10.0 8.0,10.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M20.0,4.0 L26.0,4.0 Q27.0,4.0 27.0,5.0 L27.0,9.0 Q27.0,10.0 26.0,10.0 L20.0,10.0 Q19.0,10.0 19.0,9.0 L19.0,5.0 Q19.0,4.0 20.0,4.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFF9E2AF)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M11.0,18.0 A5.0,5.0 0 1,0 21.0,18.0 A5.0,5.0 0 1,0 11.0,18.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M14.0,18.0 A2.0,2.0 0 1,0 18.0,18.0 A2.0,2.0 0 1,0 14.0,18.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFF89B4FA)),
                strokeLineWidth = 1.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

    val BrowserRecord: ImageVector by lazy {
        ImageVector.Builder(
            name = "browser-record",
            defaultWidth = 32.dp,
            defaultHeight = 32.dp,
            viewportWidth = 32f,
            viewportHeight = 32f
        ).apply {
            addPath(
                pathData = addPathNodes("M23 14 L28 11 L28 24 L23 21 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M8.0,11.0 L20.0,11.0 Q23.0,11.0 23.0,14.0 L23.0,21.0 Q23.0,24.0 20.0,24.0 L8.0,24.0 Q5.0,24.0 5.0,21.0 L5.0,14.0 Q5.0,11.0 8.0,11.0 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M10.0,17.5 A4.0,4.0 0 1,0 18.0,17.5 A4.0,4.0 0 1,0 10.0,17.5 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M12.4,17.5 A1.6,1.6 0 1,0 15.6,17.5 A1.6,1.6 0 1,0 12.4,17.5 Z"),
                fill = null,
                stroke = SolidColor(Color(0xFFA6E3A1)),
                strokeLineWidth = 1.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = addPathNodes("M6.0,8.0 A2.0,2.0 0 1,0 10.0,8.0 A2.0,2.0 0 1,0 6.0,8.0 Z"),
                fill = SolidColor(Color(0xFFF38BA8)),
                stroke = null,
                strokeLineWidth = 1.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
    }

}