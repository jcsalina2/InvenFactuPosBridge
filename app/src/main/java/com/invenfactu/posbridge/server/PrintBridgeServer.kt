package com.invenfactu.posbridge.server

import android.util.Base64
import com.invenfactu.posbridge.bluetooth.BluetoothPrinterManager
import com.invenfactu.posbridge.data.PrinterPreferences
import com.invenfactu.posbridge.print.TicketEncoder
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

class PrintBridgeServer(
    private val port: Int,
    private val prefs: PrinterPreferences,
    private val printerManager: BluetoothPrinterManager,
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val cors = newFixedLengthResponse(Response.Status.OK, MIME_PLAINTEXT, "")
        addCors(cors)
        if (session.method == Method.OPTIONS) {
            return cors
        }

        return try {
            when {
                session.method == Method.GET && session.uri == "/health" ->
                    jsonOk(
                        JSONObject()
                            .put("ok", true)
                            .put("service", "InvenFactuPosBridge")
                            .put("port", port),
                    )

                session.method == Method.GET && session.uri == "/status" -> statusResponse()

                session.method == Method.POST && session.uri == "/test" -> testResponse()

                session.method == Method.POST && session.uri == "/print" -> printResponse(session)

                else -> jsonError(Response.Status.NOT_FOUND, "Ruta no encontrada: ${session.uri}")
            }
        } catch (e: Exception) {
            jsonError(Response.Status.INTERNAL_ERROR, e.message ?: "Error interno")
        }
    }

    private fun statusResponse(): Response {
        val selected = printerManager.selectedPrinter()
        val body = JSONObject()
            .put("ok", true)
            .put("bridge", true)
            .put("port", port)
            .put("paperWidthMm", prefs.paperWidthMm)
            .put("autoCut", prefs.autoCut)
            .put("language", prefs.printerLanguage)
            .put("printerName", selected?.name)
            .put("printerAddress", selected?.address)
            .put("bluetoothEnabled", printerManager.isBluetoothEnabled())
            .put("connected", printerManager.isConnected())
        return jsonOk(body)
    }

    private fun testResponse(): Response {
        val selected = printerManager.selectedPrinter()
            ?: return jsonError(Response.Status.BAD_REQUEST, "No hay impresora seleccionada en el puente.")
        val bytes = TicketEncoder.testTicket(
            printerName = selected.name,
            language = prefs.printerLanguage,
            paperWidthMm = prefs.paperWidthMm,
            cut = prefs.autoCut,
        )
        val result = printerManager.write(bytes)
        return if (result.isSuccess) {
            jsonOk(
                JSONObject()
                    .put("ok", true)
                    .put("printed", true)
                    .put("language", prefs.printerLanguage),
            )
        } else {
            jsonError(Response.Status.INTERNAL_ERROR, result.exceptionOrNull()?.message ?: "Fallo de impresión")
        }
    }

    private fun printResponse(session: IHTTPSession): Response {
        val map = HashMap<String, String>()
        session.parseBody(map)
        val raw = map["postData"] ?: session.inputStream.bufferedReader().use { it.readText() }
        if (raw.isBlank()) {
            return jsonError(Response.Status.BAD_REQUEST, "Body JSON vacío.")
        }

        val json = JSONObject(raw)
        val cut = if (json.has("cut")) json.optBoolean("cut", prefs.autoCut) else prefs.autoCut

        val bytes = when {
            json.has("dataBase64") -> {
                val encoded = json.getString("dataBase64")
                Base64.decode(encoded, Base64.DEFAULT)
            }

            json.has("lines") -> {
                val arr: JSONArray = json.getJSONArray("lines")
                val lines = buildList {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
                TicketEncoder.fromLines(lines, prefs.printerLanguage, prefs.paperWidthMm, cut)
            }

            json.has("text") -> {
                val text = json.getString("text")
                TicketEncoder.fromLines(
                    text.split('\n'),
                    prefs.printerLanguage,
                    prefs.paperWidthMm,
                    cut,
                )
            }

            else -> {
                return jsonError(
                    Response.Status.BAD_REQUEST,
                    "Envía 'lines', 'text' o 'dataBase64'.",
                )
            }
        }

        if (printerManager.selectedPrinter() == null) {
            return jsonError(Response.Status.BAD_REQUEST, "No hay impresora seleccionada en el puente.")
        }

        val result = printerManager.write(bytes)
        return if (result.isSuccess) {
            jsonOk(
                JSONObject()
                    .put("ok", true)
                    .put("printed", true)
                    .put("bytes", bytes.size),
            )
        } else {
            jsonError(Response.Status.INTERNAL_ERROR, result.exceptionOrNull()?.message ?: "Fallo de impresión")
        }
    }

    private fun jsonOk(body: JSONObject): Response {
        val payload = body.toString()
        val response = newFixedLengthResponse(
            Response.Status.OK,
            "application/json; charset=utf-8",
            ByteArrayInputStream(payload.toByteArray(Charsets.UTF_8)),
            payload.toByteArray(Charsets.UTF_8).size.toLong(),
        )
        addCors(response)
        return response
    }

    private fun jsonError(status: Response.Status, message: String): Response {
        val payload = JSONObject().put("ok", false).put("error", message).toString()
        val response = newFixedLengthResponse(
            status,
            "application/json; charset=utf-8",
            ByteArrayInputStream(payload.toByteArray(Charsets.UTF_8)),
            payload.toByteArray(Charsets.UTF_8).size.toLong(),
        )
        addCors(response)
        return response
    }

    private fun addCors(response: Response) {
        response.addHeader("Access-Control-Allow-Origin", "*")
        response.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        response.addHeader("Access-Control-Allow-Headers", "Content-Type, Authorization")
        response.addHeader("Access-Control-Max-Age", "86400")
    }
}
