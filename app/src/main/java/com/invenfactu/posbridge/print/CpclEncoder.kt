package com.invenfactu.posbridge.print

import java.nio.charset.Charset

/**
 * Zebra ZQ320 / ZQ* receipt encoder.
 *
 * Uses ZPL with continuous media (^MNN) so the printer does NOT hunt for a
 * label gap (that hunt is what burns long stretches of blank paper).
 * Printable width on ZQ320 is ~72 mm (~576 dots @ 203 dpi), not a full 80 mm.
 */
object CpclEncoder {
    private val ascii = Charset.forName("US-ASCII")

    /** ZQ320 printable area ≈ 72 mm → 576 dots. */
    private const val DOTS_80 = 576
    /** 58 mm class ≈ 384 dots. */
    private const val DOTS_58 = 384

    // Between 18 (too small) and 22 (still large) — same for 58/80 mm.
    private const val FONT_H = 20
    private const val FONT_W = 13
    private const val LINE_HEIGHT = 22
    private const val TOP = 8
    private const val BOTTOM = 12
    private const val LEFT = 4
    /** ~13-dot glyphs: 44 cols @ 576 dots, 28 cols @ 384 dots. */
    private const val COLS_80 = 44
    private const val COLS_58 = 28

    fun columnsFor(paperWidthMm: Int): Int =
        if (paperWidthMm <= 58) COLS_58 else COLS_80

    fun fromLines(lines: List<String>, paperWidthMm: Int): ByteArray {
        val cols = columnsFor(paperWidthMm)
        val printWidth = if (paperWidthMm <= 58) DOTS_58 else DOTS_80
        val wrapped = lines.flatMap { wrapLine(EscPosEncoder.normalize(it), cols) }
        val contentLines = wrapped.ifEmpty { listOf(" ") }
        val height = TOP + contentLines.size * LINE_HEIGHT + BOTTOM

        val sb = StringBuilder()
        // Force continuous media for this job (avoids gap-sense paper waste).
        sb.append("""! U1 setvar "media.type" "continuous"""").append("\r\n")
        sb.append("""! U1 setvar "ezpl.media_type" "continuous"""").append("\r\n")

        sb.append("^XA\r\n")
        sb.append("^MNN\r\n") // continuous, no gap/mark sensing
        sb.append("^PON\r\n")
        sb.append("^LT0\r\n")
        sb.append("^PW").append(printWidth).append("\r\n")
        sb.append("^LL").append(height).append("\r\n")
        sb.append("^LH0,0\r\n")
        sb.append("^CI28\r\n")
        // Default font for the whole label (smaller = denser ticket).
        sb.append("^CF0,").append(FONT_H).append(',').append(FONT_W).append("\r\n")

        contentLines.forEachIndexed { index, line ->
            val y = TOP + index * LINE_HEIGHT
            sb.append("^FO").append(LEFT).append(',').append(y)
                .append("^A0N,").append(FONT_H).append(',').append(FONT_W)
                .append("^FD").append(escapeFd(line)).append("^FS\r\n")
        }

        sb.append("^XZ\r\n")
        return sb.toString().toByteArray(ascii)
    }

    fun testTicket(printerName: String, paperWidthMm: Int): ByteArray {
        val cols = columnsFor(paperWidthMm)
        val sep = "-".repeat(cols)
        val lines = listOf(
            "INVENFACTU - PRUEBA",
            sep,
            "Impresora: $printerName",
            "Ancho: $paperWidthMm mm ($cols col)",
            "Fecha: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale("es", "EC")).format(java.util.Date())}",
            sep,
            EscPosEncoder.padRow("1x Cafe Americano", "$2.50", cols),
            EscPosEncoder.padRow("1x Combo Desayuno", "$5.00", cols),
            sep,
            EscPosEncoder.padRow("TOTAL", "$7.50", cols),
            sep,
            "Puente Android OK",
        )
        return fromLines(lines, paperWidthMm)
    }

    private fun wrapLine(text: String, cols: Int): List<String> {
        if (text.length <= cols) return listOf(text)
        val out = ArrayList<String>()
        var rest = text
        while (rest.length > cols) {
            var breakAt = rest.lastIndexOf(' ', cols)
            if (breakAt < cols / 2) breakAt = cols
            out += rest.substring(0, breakAt).trimEnd()
            rest = rest.substring(breakAt).trimStart()
        }
        if (rest.isNotEmpty()) out += rest
        return out
    }

    private fun escapeFd(text: String): String =
        text.replace("^", " ").replace("~", " ").replace("\\", " ")
}
