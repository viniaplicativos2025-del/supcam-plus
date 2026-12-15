package pt.supcamplus

import android.widget.FrameLayout
import android.widget.LinearLayout

// Aba "Dispositivos": junta USB, Bluetooth LE e o guia de recuperação Android numa sub-navegação.
class DevicesView(private val act: android.app.Activity, askPerms: (Array<String>, () -> Unit) -> Unit) : LinearLayout(act) {

    private val body = FrameLayout(act)
    private val usb by lazy { UsbConsole(act) }
    private val ble by lazy { BleConsole(act, askPerms) }
    private val guide by lazy { DeviceGuide(act) }

    init {
        orientation = VERTICAL
        setPadding(Ui.dp(act, 12), Ui.dp(act, 8), Ui.dp(act, 12), 0)
        addView(Ui.group(act, listOf("USB-C", "Bluetooth", "Guia Android"), 0) { select(it) }, Ui.lp(act, -1, -2, b = 4))
        addView(body, Ui.lp(act, -1, 0, weight = 1f))
        select(0)
    }

    private fun select(i: Int) {
        body.removeAllViews()
        val v: android.view.View = when (i) { 0 -> usb; 1 -> ble; else -> guide }
        body.addView(v, FrameLayout.LayoutParams(-1, -1))
    }
}
