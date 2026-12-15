package pt.supcamplus

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.UUID

// Explorador Bluetooth Low Energy: procura, liga, lista serviços/características e permite
// ler/escrever/ativar notificações, para equipamento próprio sem app ou documentação.
class BleConsole(private val act: android.app.Activity, private val askPerms: (Array<String>, () -> Unit) -> Unit) : LinearLayout(act) {

    private val btManager = act.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = btManager.adapter

    private val devRow = LinearLayout(act)
    private val svcRow = LinearLayout(act)
    private val status = Ui.text(act, "Toca em Procurar para ver dispositivos BLE perto.", 13f, Ui.MUTED)
    private val log = Ui.text(act, "", 12f, Ui.TEXT)
    private val sendField = android.widget.EditText(act)
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    private var writeTarget: BluetoothGattCharacteristic? = null

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12), 0)

        addView(Ui.text(act, "Dispositivos Bluetooth LE", 15f, Ui.TEXT, true), Ui.lp(act, -1, -2, b = 6))
        addView(Ui.button(act, "Procurar (10 s)", true) { startScan() }, Ui.lp(act, -1, -2, b = 8))
        devRow.orientation = VERTICAL
        addView(devRow, Ui.lp(act, -1, -2, b = 8))

        addView(status, Ui.lp(act, -1, -2, b = 8))

        addView(Ui.text(act, "Serviços / características", 14f, Ui.TEXT, true), Ui.lp(act, -1, -2, b = 6))
        svcRow.orientation = VERTICAL
        val svcScroll = ScrollView(act)
        svcScroll.addView(svcRow)
        addView(svcScroll, Ui.lp(act, -1, 140, b = 8))

        val sv = ScrollView(act)
        log.setTextIsSelectable(true)
        sv.addView(log, Ui.lp(act, -1, -2))
        sv.setBackgroundColor(Ui.CARD)
        addView(sv, Ui.lp(act, -1, 0, weight = 1f, b = 8))

        sendField.hint = "valor em hex para escrever (01 0A FF)"
        sendField.setTextColor(Ui.TEXT)
        sendField.setHintTextColor(Ui.MUTED)
        val sendRow = LinearLayout(act)
        sendRow.orientation = HORIZONTAL
        sendRow.addView(sendField, Ui.lp(act, 0, -2, weight = 1f, r = 6))
        sendRow.addView(Ui.button(act, "Escrever", true) { writeNow() }, Ui.lp(act, -2, -2))
        addView(sendRow, Ui.lp(act, -1, -2, b = 8))

        addView(Ui.button(act, "Limpar registo", false) { log.text = "" }, Ui.lp(act, -1, -2, b = 12))
    }

    override fun onDetachedFromWindow() {
        stopScan()
        gatt?.close()
        gatt = null
        super.onDetachedFromWindow()
    }

    private fun say(s: String) {
        post { status.text = s }
    }

    private fun append(s: String) {
        post { log.append(if (log.text.isEmpty()) s else "\n$s") }
    }

    private fun scanPerms(): Array<String> =
        if (android.os.Build.VERSION.SDK_INT >= 31)
            arrayOf(android.Manifest.permission.BLUETOOTH_SCAN, android.Manifest.permission.BLUETOOTH_CONNECT)
        else
            arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION)

    private val found = LinkedHashMap<String, BluetoothDevice>()
    private val scanCb = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val d = result.device
            if (found.put(d.address, d) == null) post { addDeviceRow(d) }
        }
    }

    private fun startScan() {
        askPerms(scanPerms()) {
            val scanner = adapter?.bluetoothLeScanner
            if (adapter == null || !adapter.isEnabled) { say("Ativa o Bluetooth do telemóvel."); return@askPerms }
            if (scanner == null) { say("Scanner BLE indisponível."); return@askPerms }
            devRow.removeAllViews()
            found.clear()
            scanning = true
            say("A procurar…")
            try {
                scanner.startScan(scanCb)
            } catch (e: SecurityException) {
                say("Sem permissão Bluetooth."); return@askPerms
            }
            postDelayed({ stopScan() }, 10_000)
        }
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        try { adapter?.bluetoothLeScanner?.stopScan(scanCb) } catch (_: Exception) {}
        say("${found.size} dispositivo(s) encontrado(s).")
    }

    private fun addDeviceRow(d: BluetoothDevice) {
        val name = try { d.name } catch (_: SecurityException) { null } ?: "(sem nome)"
        val t = Ui.text(act, "$name  ${d.address}", 14f, Ui.TEXT)
        t.background = Ui.bg(Ui.CARD, 10, act)
        t.setPadding(Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12), Ui.dp(act, 12))
        t.setOnClickListener { connect(d) }
        devRow.addView(t, Ui.lp(act, -1, -2, b = 6))
    }

    private fun connect(d: BluetoothDevice) {
        askPerms(scanPerms()) {
            stopScan()
            gatt?.close()
            svcRow.removeAllViews()
            say("A ligar a ${d.address}…")
            try {
                gatt = d.connectGatt(act, false, gattCb)
            } catch (e: SecurityException) {
                say("Sem permissão Bluetooth.")
            }
        }
    }

    private val gattCb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == android.bluetooth.BluetoothProfile.STATE_CONNECTED) {
                say("Ligado. A descobrir serviços…")
                try { g.discoverServices() } catch (_: SecurityException) {}
            } else if (newState == android.bluetooth.BluetoothProfile.STATE_DISCONNECTED) {
                say("Desligado.")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            post {
                svcRow.removeAllViews()
                for (s in g.services) {
                    svcRow.addView(Ui.text(act, "Serviço ${short(s.uuid)}", 13f, Ui.MUTED, true), Ui.lp(act, -1, -2, t = 6))
                    for (c in s.characteristics) {
                        val flags = StringBuilder()
                        val canRead = c.properties and BluetoothGattCharacteristic.PROPERTY_READ != 0
                        val canWrite = c.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        val canNotify = c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
                        if (canRead) flags.append("ler ")
                        if (canWrite) flags.append("escrever ")
                        if (canNotify) flags.append("notificar ")
                        val row = Ui.text(act, "  ${short(c.uuid)}  [$flags]", 13f, Ui.TEXT)
                        row.setPadding(Ui.dp(act, 8), Ui.dp(act, 6), 0, Ui.dp(act, 6))
                        row.setOnClickListener {
                            writeTarget = c
                            append("--- selecionada ${short(c.uuid)} ---")
                            if (canRead) try { g.readCharacteristic(c) } catch (_: SecurityException) {}
                            if (canNotify) try {
                                g.setCharacteristicNotification(c, true)
                                val cccd = c.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                                if (cccd != null) {
                                    cccd.value = BluetoothGattDescriptorValue()
                                    g.writeDescriptor(cccd)
                                }
                            } catch (_: SecurityException) {}
                        }
                        svcRow.addView(row)
                    }
                }
            }
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            append("< ${short(c.uuid)}: " + show(c.value ?: ByteArray(0)))
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            append("notif ${short(c.uuid)}: " + show(c.value ?: ByteArray(0)))
        }
    }

    private fun BluetoothGattDescriptorValue(): ByteArray =
        android.bluetooth.BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE

    private fun writeNow() {
        val c = writeTarget ?: return append("seleciona primeiro uma característica.")
        val text = sendField.text.toString().trim()
        if (text.isBlank()) return
        val bytes = try {
            text.split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()
        } catch (e: Exception) {
            append("hex inválido: ${e.message}"); return
        }
        try {
            c.value = bytes
            @Suppress("DEPRECATION")
            gatt?.writeCharacteristic(c)
            append("> ${short(c.uuid)}: " + show(bytes))
        } catch (e: SecurityException) {
            append("sem permissão para escrever.")
        }
    }

    private fun short(u: UUID): String = u.toString().substringBefore('-')
    private fun show(b: ByteArray): String {
        val hex = b.joinToString(" ") { String.format("%02X", it) }
        val ascii = b.map { if (it in 32..126) it.toInt().toChar() else '.' }.joinToString("")
        return "$hex   | $ascii"
    }
}
