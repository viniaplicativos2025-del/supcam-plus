package pt.supcamplus

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbManager
import android.os.Build
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import java.util.concurrent.Executors

// Consola USB genérica: série (chips conhecidos) ou bruto (qualquer endpoint bulk), para
// configurar equipamento próprio ou capturar o protocolo quando não há documentação.
class UsbConsole(private val act: android.app.Activity) : LinearLayout(act) {

    private val io = Executors.newSingleThreadExecutor()
    private val usbManager = act.getSystemService(Context.USB_SERVICE) as UsbManager
    private val actionPermission = "pt.supcamplus.USB_PERMISSION"

    private val devRow = LinearLayout(act)
    private val status = Ui.text(act, "Sem dispositivo ligado.", 13f, Ui.MUTED)
    private val log = Ui.text(act, "", 12f, Ui.TEXT)
    private val sendField = android.widget.EditText(act)
    private var baud = 115200
    private var hexMode = false

    private var port: UsbSerialPort? = null
    private var rawConn: UsbDeviceConnection? = null
    private var rawIn: UsbEndpoint? = null
    private var rawOut: UsbEndpoint? = null
    private var reading = false

    private val permReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != actionPermission) return
            val dev = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            if (granted && dev != null) open(dev) else say("Permissão USB recusada.")
        }
    }

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12), 0)

        addView(Ui.text(act, "Dispositivos USB-C ligados", 15f, Ui.TEXT, true), Ui.lp(act, -1, -2, b = 6))
        devRow.orientation = VERTICAL
        addView(devRow, Ui.lp(act, -1, -2, b = 8))
        addView(Ui.button(act, "Procurar dispositivos", true) { refresh() }, Ui.lp(act, -1, -2, b = 8))

        addView(Ui.text(act, "Velocidade (só modo série)", 13f, Ui.MUTED), Ui.lp(act, -1, -2, b = 4))
        val bauds = listOf(9600, 19200, 38400, 57600, 115200, 230400, 921600)
        addView(Ui.group(act, bauds.map { it.toString() }, bauds.indexOf(115200)) { i -> baud = bauds[i] }, Ui.lp(act, -1, -2, b = 8))

        addView(status, Ui.lp(act, -1, -2, b = 8))

        val sv = ScrollView(act)
        log.setTextIsSelectable(true)
        sv.addView(log, Ui.lp(act, -1, -2))
        sv.setBackgroundColor(Ui.CARD)
        addView(sv, Ui.lp(act, -1, 0, weight = 1f, b = 8))

        val modeRow = LinearLayout(act)
        modeRow.orientation = HORIZONTAL
        addView(Ui.group(act, listOf("Texto", "Hex"), 0) { i -> hexMode = i == 1 }, Ui.lp(act, -1, -2, b = 6))

        sendField.hint = "a enviar (texto ou bytes em hex: 01 0A FF)"
        sendField.setTextColor(Ui.TEXT)
        sendField.setHintTextColor(Ui.MUTED)
        val sendRow = LinearLayout(act)
        sendRow.orientation = HORIZONTAL
        sendRow.addView(sendField, Ui.lp(act, 0, -2, weight = 1f, r = 6))
        sendRow.addView(Ui.button(act, "Enviar", true) { sendNow() }, Ui.lp(act, -2, -2))
        addView(sendRow, Ui.lp(act, -1, -2, b = 8))

        val toolsRow = LinearLayout(act)
        toolsRow.orientation = HORIZONTAL
        toolsRow.addView(Ui.button(act, "Copiar registo", false) { copyLog() }, Ui.lp(act, 0, -2, r = 6, weight = 1f))
        toolsRow.addView(Ui.button(act, "Guardar registo", false) { saveLog() }, Ui.lp(act, 0, -2, r = 6, weight = 1f))
        toolsRow.addView(Ui.button(act, "Limpar", false) { log.text = ""; append("(limpo)") }, Ui.lp(act, 0, -2, weight = 1f))
        addView(toolsRow, Ui.lp(act, -1, -2, b = 12))

        ContextCompat.registerReceiver(act, permReceiver, IntentFilter(actionPermission), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        try { act.unregisterReceiver(permReceiver) } catch (_: Exception) {}
        closePort()
        super.onDetachedFromWindow()
    }

    private fun say(s: String) {
        post { status.text = s }
    }

    private fun append(s: String) {
        post { log.append(if (log.text.isEmpty()) s else "\n$s") }
    }

    private fun refresh() {
        devRow.removeAllViews()
        val devices = usbManager.deviceList.values.toList()
        if (devices.isEmpty()) {
            devRow.addView(Ui.text(act, "Nenhum (verifica o cabo/adaptador USB-C OTG).", 13f, Ui.MUTED))
            return
        }
        for (d in devices) {
            val label = "${d.productName ?: "dispositivo"}  VID=${d.vendorId.toString(16)} PID=${d.productId.toString(16)}"
            val row = Ui.text(act, label, 14f, Ui.TEXT)
            row.background = Ui.bg(Ui.CARD, 10, act)
            row.setPadding(Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12))
            row.setOnClickListener { requestOpen(d) }
            devRow.addView(row, Ui.lp(act, -1, -2, b = 6))
        }
    }

    private fun requestOpen(d: UsbDevice) {
        closePort()
        if (usbManager.hasPermission(d)) {
            open(d)
            return
        }
        val flags = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val pi = PendingIntent.getBroadcast(act, 0, Intent(actionPermission), flags)
        usbManager.requestPermission(d, pi)
    }

    private fun open(d: UsbDevice) {
        say("A ligar a ${d.productName ?: d.deviceName}…")
        val driver = UsbSerialProber.getDefaultProber().probeDevice(d)
        if (driver != null) {
            try {
                val conn = usbManager.openDevice(d) ?: return say("Não consegui abrir o dispositivo.")
                val p = driver.ports[0]
                p.open(conn)
                p.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                port = p
                say("Ligado em modo série (${baud} bps). A ouvir…")
                append("--- ligado (série) ---")
                startSerialRead(p)
                return
            } catch (e: Exception) {
                append("erro ao abrir série: ${e.message}")
            }
        }
        // Sem driver série conhecido: tenta leitura/escrita bruta ao primeiro endpoint bulk que encontrar.
        try {
            val conn = usbManager.openDevice(d) ?: return say("Não consegui abrir o dispositivo.")
            for (i in 0 until d.interfaceCount) {
                val intf = d.getInterface(i)
                var inEp: UsbEndpoint? = null
                var outEp: UsbEndpoint? = null
                for (e in 0 until intf.endpointCount) {
                    val ep = intf.getEndpoint(e)
                    if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                    if (ep.direction == UsbConstants.USB_DIR_IN) inEp = ep else outEp = ep
                }
                if (inEp != null && conn.claimInterface(intf, true)) {
                    rawConn = conn
                    rawIn = inEp
                    rawOut = outEp
                    say("Ligado em modo bruto (sem driver série conhecido).")
                    append("--- ligado (bruto, interface $i) ---")
                    startRawRead()
                    return
                }
            }
            conn.close()
            say("Dispositivo sem endpoint bulk compatível (pode ser armazenamento/MTP, não série).")
        } catch (e: Exception) {
            say("Erro: ${e.message}")
        }
    }

    private fun startSerialRead(p: UsbSerialPort) {
        reading = true
        io.execute {
            val buf = ByteArray(4096)
            while (reading && port === p) {
                try {
                    val n = p.read(buf, 500)
                    if (n > 0) append("< " + show(buf.copyOf(n)))
                } catch (e: Exception) {
                    append("leitura parou: ${e.message}")
                    break
                }
            }
        }
    }

    private fun startRawRead() {
        reading = true
        io.execute {
            val buf = ByteArray(4096)
            val conn = rawConn
            val ep = rawIn
            while (reading && conn != null && ep != null) {
                val n = conn.bulkTransfer(ep, buf, buf.size, 500)
                if (n > 0) append("< " + show(buf.copyOf(n)))
            }
        }
    }

    private fun sendNow() {
        val text = sendField.text.toString()
        if (text.isBlank()) return
        val bytes = if (hexMode) {
            try {
                text.trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()
            } catch (e: Exception) {
                append("hex inválido: ${e.message}"); return
            }
        } else {
            text.toByteArray()
        }
        io.execute {
            try {
                val p = port
                val conn = rawConn
                val out = rawOut
                when {
                    p != null -> p.write(bytes, 1000)
                    conn != null && out != null -> conn.bulkTransfer(out, bytes, bytes.size, 1000)
                    else -> { append("sem ligação ativa."); return@execute }
                }
                append("> " + show(bytes))
            } catch (e: Exception) {
                append("erro a enviar: ${e.message}")
            }
        }
    }

    private fun show(b: ByteArray): String {
        val hex = b.joinToString(" ") { String.format("%02X", it) }
        val ascii = b.map { if (it in 32..126) it.toInt().toChar() else '.' }.joinToString("")
        return "$hex   | $ascii"
    }

    private fun closePort() {
        reading = false
        try { port?.close() } catch (_: Exception) {}
        port = null
        try { rawConn?.close() } catch (_: Exception) {}
        rawConn = null
        rawIn = null
        rawOut = null
    }

    private fun copyLog() {
        val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("registo USB", log.text))
        say("Registo copiado.")
    }

    private fun saveLog() {
        try {
            val dir = act.getExternalFilesDir(null) ?: act.filesDir
            val f = java.io.File(dir, "usb_${System.currentTimeMillis()}.txt")
            f.writeText(log.text.toString())
            say("Guardado em ${f.path}")
        } catch (e: Exception) {
            say("Erro a guardar: ${e.message}")
        }
    }
}
