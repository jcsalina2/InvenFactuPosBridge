package com.invenfactu.posbridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.invenfactu.posbridge.print.TicketEncoder
import com.invenfactu.posbridge.service.PrintBridgeService
import com.invenfactu.posbridge.service.resolveLanIp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private lateinit var app: PosBridgeApp
    private var pendingAction: (() -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.isEmpty() || result.values.all { it }
        if (granted) {
            pendingAction?.invoke()
            pendingAction = null
            refreshPrinterList()
            setMessage("Permisos listos.")
        } else {
            pendingAction = null
            setMessage("Se necesitan permisos de Bluetooth / notificaciones.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        app = application as PosBridgeApp

        findViewById<MaterialButton>(R.id.btnStartBridge).setOnClickListener {
            withPermissions {
                PrintBridgeService.start(this)
                setMessage("Puente iniciado.")
            }
        }
        findViewById<MaterialButton>(R.id.btnStopBridge).setOnClickListener {
            PrintBridgeService.stop(this)
            setMessage("Puente detenido.")
        }
        findViewById<MaterialButton>(R.id.btnRefreshPrinters).setOnClickListener {
            withPermissions { refreshPrinterList() }
        }
        findViewById<MaterialButton>(R.id.btnClearPrinter).setOnClickListener {
            app.printerManager.clearSelection()
            app.refreshSelection()
            refreshSelectedLabel()
            setMessage("Impresora deseleccionada.")
        }
        findViewById<MaterialButton>(R.id.btnTestPrint).setOnClickListener { printTest() }

        findViewById<View>(R.id.radio58).setOnClickListener {
            app.prefs.paperWidthMm = 58
            app.refreshSelection()
        }
        findViewById<View>(R.id.radio80).setOnClickListener {
            app.prefs.paperWidthMm = 80
            app.refreshSelection()
        }
        findViewById<SwitchMaterial>(R.id.switchCut).setOnCheckedChangeListener { _, checked ->
            app.prefs.autoCut = checked
            app.refreshSelection()
        }
        findViewById<View>(R.id.radioEscPos).setOnClickListener {
            app.prefs.printerLanguage = TicketEncoder.LANG_ESCPOS
            app.refreshSelection()
            setMessage("Lenguaje: ESC/POS")
        }
        findViewById<View>(R.id.radioCpcl).setOnClickListener {
            app.prefs.printerLanguage = TicketEncoder.LANG_CPCL
            app.prefs.autoCut = false
            app.refreshSelection()
            setMessage("Lenguaje: Zebra (ZPL continuo)")
        }

        lifecycleScope.launch {
            app.bridgeState.collectLatest { state ->
                val ip = state.lanIp ?: resolveLanIp(this@MainActivity) ?: "IP_DEL_TELEFONO"
                val port = state.activePort ?: state.bridgePort
                findViewById<TextView>(R.id.txtEndpoint).text = "http://$ip:$port"
                findViewById<TextView>(R.id.txtBridgeStatus).text =
                    if (state.running) "Puente activo" else "Puente detenido"
                findViewById<SwitchMaterial>(R.id.switchCut).isChecked = state.autoCut
                if (state.paperWidthMm == 58) {
                    findViewById<View>(R.id.radio58).isSelected = true
                    findViewById<android.widget.RadioButton>(R.id.radio58).isChecked = true
                } else {
                    findViewById<android.widget.RadioButton>(R.id.radio80).isChecked = true
                }
                if (state.printerLanguage == TicketEncoder.LANG_CPCL) {
                    findViewById<android.widget.RadioButton>(R.id.radioCpcl).isChecked = true
                } else {
                    findViewById<android.widget.RadioButton>(R.id.radioEscPos).isChecked = true
                }
                refreshSelectedLabel()
            }
        }

        refreshPrinterList()
    }

    private fun refreshSelectedLabel() {
        val selected = app.printerManager.selectedPrinter()
        findViewById<TextView>(R.id.txtSelectedPrinter).text =
            selected?.let { "${it.name} (${it.address})" } ?: "Ninguna seleccionada"
    }

    private fun refreshPrinterList() {
        val container = findViewById<LinearLayout>(R.id.listPrinters)
        container.removeAllViews()
        val printers = runCatching { app.printerManager.bondedPrinters() }.getOrDefault(emptyList())
        if (printers.isEmpty()) {
            val empty = TextView(this)
            empty.text = "No hay dispositivos emparejados."
            empty.setTextColor(0xFF64748B.toInt())
            container.addView(empty)
            return
        }
        val selectedAddress = app.prefs.printerAddress
        printers.forEach { printer ->
            val card = MaterialCardView(this)
            val pad = (12 * resources.displayMetrics.density).toInt()
            card.setContentPadding(pad, pad, pad, pad)
            card.cardElevation = 0f
            if (printer.address == selectedAddress) {
                card.setCardBackgroundColor(0x33C5A059)
            }
            val label = TextView(this)
            label.text = "${printer.name}\n${printer.address}"
            label.setTextColor(0xFF0A2540.toInt())
            card.addView(label)
            card.setOnClickListener {
                app.printerManager.selectPrinter(printer)
                app.refreshSelection()
                refreshPrinterList()
                refreshSelectedLabel()
                val lang = if (app.prefs.printerLanguage == TicketEncoder.LANG_CPCL) {
                    "Zebra/ZPL"
                } else {
                    "ESC/POS"
                }
                setMessage("Seleccionada: ${printer.name} ($lang)")
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            lp.bottomMargin = pad / 2
            container.addView(card, lp)
        }
    }

    private fun printTest() {
        withPermissions {
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    val selected = app.printerManager.selectedPrinter()
                        ?: return@withContext Result.failure(IllegalStateException("Sin impresora"))
                    val bytes = TicketEncoder.testTicket(
                        selected.name,
                        app.prefs.printerLanguage,
                        app.prefs.paperWidthMm,
                        app.prefs.autoCut,
                    )
                    app.printerManager.write(bytes)
                }
                val lang = app.prefs.printerLanguage.uppercase()
                val msg = if (result.isSuccess) {
                    "Prueba enviada ($lang)."
                } else {
                    result.exceptionOrNull()?.message ?: "Error de impresión"
                }
                setMessage(msg)
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun withPermissions(action: () -> Unit) {
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isEmpty()) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun setMessage(msg: String) {
        findViewById<TextView>(R.id.txtMessage).text = msg
    }
}
