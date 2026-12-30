package id.kas.buku.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun lineIcon(name: String, block: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).path(
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.75f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
    ).build()

private fun multiPathIcon(name: String, vararg paths: PathBuilder.() -> Unit): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
    for (p in paths) {
        builder.path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = p,
        )
    }
    return builder.build()
}

object AppIcons {
    val Ledger: ImageVector by lazy {
        multiPathIcon(
            "Ledger",
            {
                moveTo(5.5f, 4f)
                lineTo(17.5f, 4f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19f, 5.5f)
                lineTo(19f, 18.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 17.5f, 20f)
                lineTo(5.5f, 20f)
                arcTo(1.5f, 1.5f, 0f, false, true, 4f, 18.5f)
                lineTo(4f, 5.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 4f)
                close()
            },
            { moveTo(8.5f, 4f); lineTo(8.5f, 20f) },
            { moveTo(11.5f, 9.5f); lineTo(15.5f, 9.5f); moveTo(11.5f, 13.5f); lineTo(14.5f, 13.5f) },
        )
    }

    val Cashier: ImageVector by lazy {
        multiPathIcon(
            "Cashier",
            {
                moveTo(6f, 4f)
                lineTo(18f, 4f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 5.5f)
                lineTo(19.5f, 19.5f)
                lineTo(16.5f, 17.5f)
                lineTo(14f, 19.5f)
                lineTo(12f, 17.5f)
                lineTo(10f, 19.5f)
                lineTo(7.5f, 17.5f)
                lineTo(4.5f, 19.5f)
                lineTo(4.5f, 5.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 6f, 4f)
                close()
            },
            { moveTo(9f, 9f); lineTo(15f, 9f); moveTo(9f, 13f); lineTo(13f, 13f) },
        )
    }

    val History: ImageVector by lazy {
        multiPathIcon(
            "History",
            { moveTo(12f, 4f); arcTo(8f, 8f, 0f, true, true, 11.99f, 4f); close() },
            { moveTo(12f, 8f); lineTo(12f, 12.2f); lineTo(15f, 14f) },
        )
    }

    val Report: ImageVector by lazy {
        multiPathIcon(
            "Report",
            { moveTo(4f, 19.5f); lineTo(20f, 19.5f) },
            { moveTo(7.5f, 16.5f); lineTo(7.5f, 12f) },
            { moveTo(12f, 16.5f); lineTo(12f, 7f) },
            { moveTo(16.5f, 16.5f); lineTo(16.5f, 10f) },
        )
    }

    val Settings: ImageVector by lazy {
        multiPathIcon(
            "Settings",
            { moveTo(4f, 8f); lineTo(7.5f, 8f) },
            { moveTo(12.5f, 8f); lineTo(20f, 8f) },
            { moveTo(10f, 5.8f); arcTo(2.2f, 2.2f, 0f, true, true, 9.99f, 5.8f); close() },
            { moveTo(4f, 16f); lineTo(11.5f, 16f) },
            { moveTo(16.5f, 16f); lineTo(20f, 16f) },
            { moveTo(14f, 13.8f); arcTo(2.2f, 2.2f, 0f, true, true, 13.99f, 13.8f); close() },
        )
    }

    val Income: ImageVector by lazy {
        lineIcon("Income") {
            moveTo(17f, 7f); lineTo(7f, 17f)
            moveTo(14f, 17f); lineTo(7f, 17f); lineTo(7f, 10f)
        }
    }

    val Expense: ImageVector by lazy {
        lineIcon("Expense") {
            moveTo(7f, 17f); lineTo(17f, 7f)
            moveTo(10f, 7f); lineTo(17f, 7f); lineTo(17f, 14f)
        }
    }

    val Plus: ImageVector by lazy {
        lineIcon("Plus") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    }

    val Minus: ImageVector by lazy {
        lineIcon("Minus") { moveTo(5f, 12f); lineTo(19f, 12f) }
    }

    val Check: ImageVector by lazy {
        lineIcon("Check") { moveTo(5f, 12.5f); lineTo(9.8f, 17f); lineTo(19f, 7.5f) }
    }

    val Close: ImageVector by lazy {
        lineIcon("Close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    }

    val Search: ImageVector by lazy {
        multiPathIcon(
            "Search",
            { moveTo(11f, 4.5f); arcTo(6f, 6f, 0f, true, true, 10.99f, 4.5f); close() },
            { moveTo(15.5f, 15.5f); lineTo(19.5f, 19.5f) },
        )
    }

    val Print: ImageVector by lazy {
        multiPathIcon(
            "Print",
            { moveTo(7.5f, 8.5f); lineTo(7.5f, 4f); lineTo(16.5f, 4f); lineTo(16.5f, 8.5f) },
            {
                moveTo(5.5f, 8.5f); lineTo(18.5f, 8.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 20f, 10f)
                lineTo(20f, 15f)
                arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 16.5f)
                lineTo(16.5f, 16.5f)
                moveTo(7.5f, 16.5f); lineTo(5.5f, 16.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 4f, 15f)
                lineTo(4f, 10f)
                arcTo(1.5f, 1.5f, 0f, false, true, 5.5f, 8.5f)
            },
            { moveTo(7.5f, 13.5f); lineTo(16.5f, 13.5f); lineTo(16.5f, 19.5f); lineTo(7.5f, 19.5f); close() },
        )
    }

    val Share: ImageVector by lazy {
        lineIcon("Share") {
            moveTo(20f, 4f); lineTo(10f, 14f)
            moveTo(20f, 4f); lineTo(14f, 20f); lineTo(10f, 14f); lineTo(4f, 10f); close()
        }
    }

    val Edit: ImageVector by lazy {
        lineIcon("Edit") {
            moveTo(4f, 20f); lineTo(8f, 19f); lineTo(18.5f, 8.5f); lineTo(15.5f, 5.5f); lineTo(5f, 16f); close()
        }
    }

    val Trash: ImageVector by lazy {
        multiPathIcon(
            "Trash",
            { moveTo(4.5f, 7f); lineTo(19.5f, 7f) },
            { moveTo(9f, 7f); lineTo(9f, 4.5f); lineTo(15f, 4.5f); lineTo(15f, 7f) },
            { moveTo(6.5f, 7f); lineTo(7.5f, 19.5f); lineTo(16.5f, 19.5f); lineTo(17.5f, 7f) },
        )
    }

    val Download: ImageVector by lazy {
        multiPathIcon(
            "Download",
            { moveTo(12f, 4.5f); lineTo(12f, 15f) },
            { moveTo(7.5f, 10.5f); lineTo(12f, 15f); lineTo(16.5f, 10.5f) },
            { moveTo(5f, 19f); lineTo(19f, 19f) },
        )
    }

    val Upload: ImageVector by lazy {
        multiPathIcon(
            "Upload",
            { moveTo(12f, 15f); lineTo(12f, 4.5f) },
            { moveTo(7.5f, 9f); lineTo(12f, 4.5f); lineTo(16.5f, 9f) },
            { moveTo(5f, 19f); lineTo(19f, 19f) },
        )
    }

    val Cloud: ImageVector by lazy {
        multiPathIcon(
            "Cloud",
            {
                moveTo(7f, 18f)
                lineTo(17.2f, 18f)
                arcTo(3.8f, 3.8f, 0f, false, false, 17.7f, 10.4f)
                arcTo(5f, 5f, 0f, false, false, 8.2f, 8.8f)
                arcTo(4.2f, 4.2f, 0f, false, false, 7f, 18f)
                close()
            },
            { moveTo(12f, 11f); lineTo(12f, 16f); moveTo(9.8f, 13.2f); lineTo(12f, 11f); lineTo(14.2f, 13.2f) },
        )
    }

    val Bluetooth: ImageVector by lazy {
        lineIcon("Bluetooth") {
            moveTo(7.5f, 7.5f); lineTo(16.5f, 16.5f); lineTo(12f, 20.5f)
            lineTo(12f, 3.5f); lineTo(16.5f, 7.5f); lineTo(7.5f, 16.5f)
        }
    }
}
