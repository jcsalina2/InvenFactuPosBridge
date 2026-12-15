package com.invenfactu.posbridge.data

import android.content.Context

class PrinterPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var printerAddress: String?
        get() = prefs.getString(KEY_ADDRESS, null)
        set(value) = prefs.edit().putString(KEY_ADDRESS, value).apply()

    var printerName: String?
        get() = prefs.getString(KEY_NAME, null)
        set(value) = prefs.edit().putString(KEY_NAME, value).apply()

    var paperWidthMm: Int
        get() = prefs.getInt(KEY_PAPER, 80)
        set(value) = prefs.edit().putInt(KEY_PAPER, if (value == 58) 58 else 80).apply()

    var autoCut: Boolean
        get() = prefs.getBoolean(KEY_CUT, true)
        set(value) = prefs.edit().putBoolean(KEY_CUT, value).apply()

    /** escpos | cpcl — Zebra ZQ320 needs cpcl */
    var printerLanguage: String
        get() = prefs.getString(KEY_LANG, null)
            ?: com.invenfactu.posbridge.print.TicketEncoder.detectLanguage(printerName)
        set(value) = prefs.edit().putString(
            KEY_LANG,
            if (value == com.invenfactu.posbridge.print.TicketEncoder.LANG_CPCL) {
                com.invenfactu.posbridge.print.TicketEncoder.LANG_CPCL
            } else {
                com.invenfactu.posbridge.print.TicketEncoder.LANG_ESCPOS
            },
        ).apply()

    var bridgePort: Int
        get() = prefs.getInt(KEY_PORT, DEFAULT_PORT)
        set(value) = prefs.edit().putInt(KEY_PORT, value.coerceIn(1024, 65535)).apply()

    fun clearPrinter() {
        prefs.edit()
            .remove(KEY_ADDRESS)
            .remove(KEY_NAME)
            .apply()
    }

    companion object {
        const val DEFAULT_PORT = 9101
        private const val PREFS = "pos_bridge_prefs"
        private const val KEY_ADDRESS = "printer_address"
        private const val KEY_NAME = "printer_name"
        private const val KEY_PAPER = "paper_width_mm"
        private const val KEY_CUT = "auto_cut"
        private const val KEY_LANG = "printer_language"
        private const val KEY_PORT = "bridge_port"
    }
}
