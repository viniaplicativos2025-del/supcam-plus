package pt.devtools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

// App independente: consola USB-C, Bluetooth LE e guia de recuperação Android, para equipamento
// próprio (não depende de nenhuma outra app/APK).
class MainActivity : ComponentActivity() {

    private var permDone: (() -> Unit)? = null
    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permDone?.invoke()
        permDone = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.BG
        val devices = DevicesView(this) { list, done ->
            permDone = done
            perms.launch(list)
        }
        setContentView(devices)
    }
}
