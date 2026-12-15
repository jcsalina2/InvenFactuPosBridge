package com.invenfactu.posbridge

import android.app.Application
import com.invenfactu.posbridge.bluetooth.BluetoothPrinterManager
import com.invenfactu.posbridge.data.PrinterPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class PosBridgeApp : Application() {
    lateinit var prefs: PrinterPreferences
        private set
    lateinit var printerManager: BluetoothPrinterManager
        private set

    private val _bridgeState = MutableStateFlow(BridgeUiState())
    val bridgeState: StateFlow<BridgeUiState> = _bridgeState.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        prefs = PrinterPreferences(this)
        printerManager = BluetoothPrinterManager(this, prefs)
        _bridgeState.value = BridgeUiState(
            paperWidthMm = prefs.paperWidthMm,
            autoCut = prefs.autoCut,
            printerLanguage = prefs.printerLanguage,
            bridgePort = prefs.bridgePort,
            selectedName = prefs.printerName,
            selectedAddress = prefs.printerAddress,
        )
    }

    fun setBridgeRunning(running: Boolean, ip: String?, port: Int?) {
        _bridgeState.update {
            it.copy(
                running = running,
                lanIp = ip,
                activePort = port,
            )
        }
    }

    fun refreshSelection() {
        _bridgeState.update {
            it.copy(
                selectedName = prefs.printerName,
                selectedAddress = prefs.printerAddress,
                paperWidthMm = prefs.paperWidthMm,
                autoCut = prefs.autoCut,
                printerLanguage = prefs.printerLanguage,
                bridgePort = prefs.bridgePort,
            )
        }
    }
}

data class BridgeUiState(
    val running: Boolean = false,
    val lanIp: String? = null,
    val activePort: Int? = null,
    val selectedName: String? = null,
    val selectedAddress: String? = null,
    val paperWidthMm: Int = 80,
    val autoCut: Boolean = true,
    val printerLanguage: String = "escpos",
    val bridgePort: Int = PrinterPreferences.DEFAULT_PORT,
)
