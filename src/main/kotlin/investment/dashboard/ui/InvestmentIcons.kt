package investment.dashboard.ui

import javafx.scene.Group
import javafx.scene.Node
import javafx.scene.shape.*
import javafx.scene.paint.Color

/**
 * Factory for investment template icons rendered as native JavaFX vector graphics.
 *
 * Each icon is composed of JavaFX shapes (Rectangle, Circle, Line, Polygon, SVGPath)
 * grouped together, allowing theme-aware coloring and clean scaling.
 *
 * Selected designs:
 * - Livret A:  A2 — Safe/Vault with dial (line style)
 * - PEA:       P1 — Candlestick chart with uptrend (bourse)
 * - PEA-PME:   D7 — Hexagon network with satellites (geometric)
 */
object InvestmentIcons {

    // Theme accent colors
    const val BLUE = "#4f8ef7"
    const val GREEN = "#4ade80"
    const val RED = "#f87171"
    const val PURPLE = "#a78bfa"
    const val PURPLE_LIGHT = "#c4b5fd"
    const val BG_DARK = "#1c1f29"

    private const val SIZE = 80.0 // Base icon size (viewBox is 80x80)

    /**
     * Returns the icon node for a template ID, scaled to the given size.
     *
     * The raw icon group is normalized first (translated so its bounds start
     * at 0,0 and scaled so its largest dimension equals [size]): this keeps
     * every icon in the same square box regardless of its original drawing
     * coordinates, so cards align consistently.
     */
    fun create(templateId: String, size: Double = 64.0, iconColor: String? = null): Node {
        val raw = when (templateId) {
            "livret_a" -> createSafeVault(iconColor ?: BLUE)
            "pea" -> createCandlestick(iconColor ?: GREEN)
            "pea_pme" -> createHexagonNetwork(iconColor ?: PURPLE)
            else -> createSafeVault(iconColor ?: BLUE)
        }
        val bounds = raw.layoutBounds
        val content = Group(raw).apply {
            translateX = -bounds.minX
            translateY = -bounds.minY
        }
        val maxDim = maxOf(bounds.width, bounds.height).takeIf { it > 0.0 } ?: SIZE
        val scale = size / maxDim
        return Group(content).apply {
            scaleX = scale
            scaleY = scale
        }
    }

    // ==================== A2: Safe/Vault (Livret A) ====================

    private fun createSafeVault(color: String): Group {
        val c = Color.web(color)
        val bg = Color.web(BG_DARK)
        val g = Group()

        // Outer safe body (rounded rect)
        val body = Rectangle(5.0, 5.0, 60.0, 60.0).apply {
            arcWidth = 8.0; arcHeight = 8.0
            fill = Color.TRANSPARENT
            stroke = c; strokeWidth = 2.5
        }

        // Inner door
        val door = Rectangle(12.0, 12.0, 46.0, 46.0).apply {
            arcWidth = 4.0; arcHeight = 4.0
            fill = Color.TRANSPARENT
            stroke = c; strokeWidth = 2.0
        }

        // Dial outer circle
        val dialOuter = Circle(35.0, 35.0, 12.0).apply {
            fill = Color.TRANSPARENT
            stroke = c; strokeWidth = 2.5
        }

        // Dial center dot
        val dialCenter = Circle(35.0, 35.0, 3.0).apply {
            fill = c
        }

        // Dial tick marks (8 ticks around the dial)
        val ticks = Group()
        for (i in 0 until 8) {
            val angle = Math.toRadians(i * 45.0)
            val x1 = 35 + 9 * Math.cos(angle)
            val y1 = 35 + 9 * Math.sin(angle)
            val x2 = 35 + 12 * Math.cos(angle)
            val y2 = 35 + 12 * Math.sin(angle)
            ticks.children.add(Line(x1, y1, x2, y2).apply {
                stroke = c; strokeWidth = 1.5
            })
        }

        // Handle (two horizontal bars on the right)
        val handle1 = Line(52.0, 30.0, 60.0, 30.0).apply {
            stroke = c; strokeWidth = 3.0; strokeLineCap = StrokeLineCap.ROUND
        }
        val handle2 = Line(52.0, 40.0, 60.0, 40.0).apply {
            stroke = c; strokeWidth = 3.0; strokeLineCap = StrokeLineCap.ROUND
        }

        // Hinges (left side)
        val hinge1 = Rectangle(2.0, 15.0, 5.0, 8.0).apply {
            arcWidth = 2.0; arcHeight = 2.0
            fill = c
        }
        val hinge2 = Rectangle(2.0, 47.0, 5.0, 8.0).apply {
            arcWidth = 2.0; arcHeight = 2.0
            fill = c
        }

        // Legs
        val leg1 = Line(12.0, 65.0, 12.0, 72.0).apply {
            stroke = c; strokeWidth = 2.5; strokeLineCap = StrokeLineCap.ROUND
        }
        val leg2 = Line(58.0, 65.0, 58.0, 72.0).apply {
            stroke = c; strokeWidth = 2.5; strokeLineCap = StrokeLineCap.ROUND
        }

        // Euro symbol in dial center area
        val euro = javafx.scene.text.Text("€").apply {
            x = 28.0; y = 52.0
            fill = c
            font = javafx.scene.text.Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 10.0)
        }

        g.children.addAll(body, door, dialOuter, ticks, dialCenter, handle1, handle2, hinge1, hinge2, leg1, leg2, euro)
        return g
    }

    // ==================== P1: Candlestick Chart (PEA) ====================

    private fun createCandlestick(color: String): Group {
        val up = Color.web(color)
        val down = Color.web(RED)
        val g = Group()

        // Baseline
        val baseline = Line(0.0, 72.0, 76.0, 72.0).apply {
            stroke = Color.web("#2a2e3a"); strokeWidth = 1.0
        }
        g.children.add(baseline)

        // Candle data: (x, wickTop, wickBottom, bodyTop, bodyBottom, isUp)
        val candles = listOf(
            doubleArrayOf(8.0, 52.0, 68.0, 56.0, 66.0, 1.0),   // up
            doubleArrayOf(18.0, 44.0, 64.0, 48.0, 60.0, 0.0),  // down
            doubleArrayOf(28.0, 36.0, 56.0, 40.0, 52.0, 1.0),  // up
            doubleArrayOf(38.0, 26.0, 48.0, 30.0, 44.0, 1.0),  // up big
            doubleArrayOf(48.0, 22.0, 38.0, 26.0, 34.0, 0.0),  // down small
            doubleArrayOf(58.0, 14.0, 34.0, 18.0, 30.0, 1.0),  // up
            doubleArrayOf(68.0, 4.0, 26.0, 8.0, 22.0, 1.0),    // up big
            doubleArrayOf(78.0, 8.0, 22.0, 12.0, 20.0, 0.0),   // down
            doubleArrayOf(88.0, 0.0, 18.0, 4.0, 14.0, 1.0),    // up
        )

        // Scale x positions to fit in 80px width (candles span 8-88, scale to 4-72)
        val xScale = 68.0 / 80.0
        val xOffset = 4.0

        for (candle in candles) {
            val rawX = candle[0]
            val x = xOffset + (rawX - 8.0) * xScale
            val wickTop = candle[1]
            val wickBottom = candle[2]
            val bodyTop = candle[3]
            val bodyBottom = candle[4]
            val isUp = candle[5] > 0.5
            val candleColor = if (isUp) up else down

            // Wick (vertical line)
            val wick = Line(x, wickTop, x, wickBottom).apply {
                stroke = candleColor; strokeWidth = 1.5
            }

            // Body (rectangle)
            val bodyWidth = 5.0
            val body = Rectangle(x - bodyWidth / 2, bodyTop, bodyWidth, bodyBottom - bodyTop).apply {
                fill = candleColor
            }

            g.children.addAll(wick, body)
        }

        // Trend line (dashed, going up)
        val trendPoints = listOf(
            4.0 to 60.0, 16.0 to 48.0, 28.0 to 40.0,
            40.0 to 28.0, 52.0 to 20.0, 64.0 to 10.0, 72.0 to 4.0
        )
        val trendLine = Polyline().apply {
            points.addAll(trendPoints.flatMap { listOf(it.first, it.second) })
            stroke = up; strokeWidth = 1.5
            strokeDashArray.addAll(4.0, 3.0)
            opacity = 0.5
            fill = Color.TRANSPARENT
        }
        g.children.add(trendLine)

        // Trend arrow head
        val arrow = Polygon(68.0, 2.0, 76.0, 4.0, 70.0, 9.0).apply {
            fill = up; opacity = 0.6
        }
        g.children.add(arrow)

        return g
    }

    // ==================== D7: Hexagon Network (PEA-PME) ====================

    private fun createHexagonNetwork(color: String): Group {
        val c = Color.web(color)
        val cLight = Color.web(PURPLE_LIGHT)
        val bg = Color.web(BG_DARK)
        val g = Group()

        val cx = 40.0
        val cy = 40.0

        // Central hexagon (outer)
        val hexOuter = Polygon(
            cx, cy - 32.0,   // top
            cx + 27.7, cy - 16.0,  // top-right
            cx + 27.7, cy + 16.0,  // bottom-right
            cx, cy + 32.0,   // bottom
            cx - 27.7, cy + 16.0,  // bottom-left
            cx - 27.7, cy - 16.0   // top-left
        ).apply {
            fill = Color.TRANSPARENT
            stroke = c; strokeWidth = 2.5
            strokeLineJoin = StrokeLineJoin.ROUND
        }

        // Central hexagon (inner fill)
        val hexInner = Polygon(
            cx, cy - 24.0,
            cx + 20.8, cy - 12.0,
            cx + 20.8, cy + 12.0,
            cx, cy + 24.0,
            cx - 20.8, cy + 12.0,
            cx - 20.8, cy - 12.0
        ).apply {
            fill = c
            opacity = 0.12
        }

        g.children.addAll(hexInner, hexOuter)

        // Satellite nodes: top, right, left, bottom
        val satellites = listOf(
            doubleArrayOf(cx, cy - 44.0),   // top
            doubleArrayOf(cx + 44.0, cy),    // right
            doubleArrayOf(cx - 44.0, cy),    // left
            doubleArrayOf(cx, cy + 44.0),    // bottom
        )

        // Connecting dashed lines (from hexagon edge to satellite)
        val connections = listOf(
            doubleArrayOf(cx, cy - 32.0, cx, cy - 38.0),       // top
            doubleArrayOf(cx + 27.7, cy - 8.0, cx + 38.0, cy - 3.0),  // right
            doubleArrayOf(cx - 27.7, cy - 8.0, cx - 38.0, cy - 3.0),  // left
            doubleArrayOf(cx, cy + 32.0, cx, cy + 38.0),       // bottom
        )

        for (conn in connections) {
            val line = Line(conn[0], conn[1], conn[2], conn[3]).apply {
                stroke = c; strokeWidth = 1.5
                strokeDashArray.addAll(3.0, 2.0)
                opacity = 0.7
            }
            g.children.add(line)
        }

        // Satellite circles with small building icons inside
        for (sat in satellites) {
            val satX = sat[0]
            val satY = sat[1]

            val circle = Circle(satX, satY, 7.0).apply {
                fill = bg
                stroke = c; strokeWidth = 2.0
            }
            g.children.add(circle)

            // Small building icon inside satellite
            val building = Rectangle(satX - 2.5, satY - 3.0, 5.0, 6.0).apply {
                fill = c
                opacity = 0.7
            }
            g.children.add(building)

            // Building windows (tiny dots)
            val win1 = Rectangle(satX - 1.5, satY - 2.0, 1.0, 1.0).apply { fill = bg }
            val win2 = Rectangle(satX + 0.5, satY - 2.0, 1.0, 1.0).apply { fill = bg }
            val win3 = Rectangle(satX - 1.5, satY + 0.5, 1.0, 1.0).apply { fill = bg }
            val win4 = Rectangle(satX + 0.5, satY + 0.5, 1.0, 1.0).apply { fill = bg }
            g.children.addAll(win1, win2, win3, win4)
        }

        // "PME" text in center
        val pmeText = javafx.scene.text.Text("PME").apply {
            x = cx - 14.0
            y = cy + 5.0
            fill = c
            font = javafx.scene.text.Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 13.0)
        }
        g.children.add(pmeText)

        return g
    }
}
