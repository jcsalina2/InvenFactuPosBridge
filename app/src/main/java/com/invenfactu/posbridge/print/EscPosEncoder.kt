package com.invenfactu.posbridge.print

import java.nio.charset.Charset

object EscPosEncoder {
    private val ascii = Charset.forName("US-ASCII")

    fun columnsFor(paperWidthMm: Int): Int =
        if (paperWidthMm <= 58) 32 else 48

    fun fromLines(lines: List<String>, cut: Boolean): ByteArray {
        val body = lines.joinToString("\n") { normalize(it) } + "\n\n\n"
        val out = ArrayList<Byte>(body.length + 40)
        // ESC @ — initialize
        out += 0x1b
        out += 0x40
        // ESC a 0 — left align
        out += 0x1b
        out += 0x61
        out += 0x00
        // ESC M 1 — Font B (smaller; typical POS mobile / 58–80 mm)
        out += 0x1b
        out += 0x4d
        out += 0x01
        // GS ! 0 — no width/height magnification
        out += 0x1d
        out += 0x21
        out += 0x00
        // ESC t 0 — PC437
        out += 0x1b
        out += 0x74
        out += 0x00
        body.toByteArray(ascii).forEach { out += it }
        // ESC d 3 — feed a few lines
        out += 0x1b
        out += 0x64
        out += 0x03
        if (cut) {
            // GS V 1 — partial cut (safer on mobile POS without full cutter)
            out += 0x1d
            out += 0x56
            out += 0x01
        }
        return out.toByteArray()
    }

    fun testTicket(printerName: String, paperWidthMm: Int, cut: Boolean): ByteArray {
        val cols = columnsFor(paperWidthMm)
        val sep = "-".repeat(cols)
        val lines = listOf(
            "INVENFACTU - PRUEBA",
            sep,
            "Impresora: $printerName",
            "Lenguaje: ESC/POS",
            "Ancho: $paperWidthMm mm ($cols col)",
            "Fecha: ${java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale("es", "EC")).format(java.util.Date())}",
            sep,
            padRow("1x Cafe Americano", "$2.50", cols),
            padRow("1x Combo Desayuno", "$5.00", cols),
            sep,
            padRow("TOTAL", "$7.50", cols),
            sep,
            "Puente Android OK",
        )
        return fromLines(lines, cut)
    }

    fun normalize(text: String): String {
        val nfd = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        return nfd
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ñ', 'n')
            .replace('Ñ', 'N')
            .map { ch -> if (ch.code in 0x20..0x7E || ch == '\n') ch else ' ' }
            .joinToString("")
    }

    fun padRow(left: String, right: String, cols: Int): String {
        val l = normalize(left)
        val r = normalize(right)
        if (l.length + r.length + 1 > cols) {
            val maxLeft = maxOf(1, cols - r.length - 1)
            return "${l.take(maxLeft)} $r"
        }
        val space = maxOf(1, cols - l.length - r.length)
        return l + " ".repeat(space) + r
    }
}
