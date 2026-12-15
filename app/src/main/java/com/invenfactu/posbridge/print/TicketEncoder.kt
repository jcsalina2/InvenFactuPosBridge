package com.invenfactu.posbridge.print

object TicketEncoder {
    const val LANG_ESCPOS = "escpos"
    const val LANG_CPCL = "cpcl"

    fun detectLanguage(printerName: String?): String {
        val n = printerName.orEmpty().lowercase()
        return if (
            n.contains("zebra") ||
            n.contains("zq320") ||
            n.contains("zq220") ||
            n.contains("zq520") ||
            n.contains("zq630") ||
            Regex("""\bzq\d""").containsMatchIn(n)
        ) {
            LANG_CPCL
        } else {
            LANG_ESCPOS
        }
    }

    fun fromLines(
        lines: List<String>,
        language: String,
        paperWidthMm: Int,
        cut: Boolean,
    ): ByteArray {
        return when (language) {
            LANG_CPCL -> CpclEncoder.fromLines(lines, paperWidthMm)
            else -> EscPosEncoder.fromLines(lines, cut)
        }
    }

    fun testTicket(
        printerName: String,
        language: String,
        paperWidthMm: Int,
        cut: Boolean,
    ): ByteArray {
        return when (language) {
            LANG_CPCL -> CpclEncoder.testTicket(printerName, paperWidthMm)
            else -> EscPosEncoder.testTicket(printerName, paperWidthMm, cut)
        }
    }
}
