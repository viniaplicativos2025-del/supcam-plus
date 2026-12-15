package pt.supcamplus

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {

    private lateinit var content: FrameLayout
    private lateinit var live: LiveView
    private lateinit var editor: EditorView
    private lateinit var devices: DevicesView
    private lateinit var tLive: TextView
    private lateinit var tEdit: TextView
    private lateinit var tCard: TextView
    private lateinit var tDev: TextView
    private lateinit var card: CardView

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) editor.load(uri)
    }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) editor.setMusic(uri)
    }

    private var permDone: (() -> Unit)? = null
    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permDone?.invoke()
        permDone = null
    }

    private fun askTrackPerms(done: () -> Unit) {
        askPerms(
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
                android.Manifest.permission.POST_NOTIFICATIONS
            ), done
        )
    }

    // Genérico: usado também pela aba Dispositivos (permissões Bluetooth).
    private fun askPerms(list: Array<String>, done: () -> Unit) {
        permDone = done
        perms.launch(list)
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Trace.init(this)
        Trace.log("onCreate")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                Trace.log("CRASH ${e.javaClass.simpleName} ${e.message}")
                java.io.File(filesDir, "crash.txt").writeText("thread ${t.name}\n" + android.util.Log.getStackTraceString(e))
            } catch (_: Exception) {
            }
            prev?.uncaughtException(t, e)
        }
        window.statusBarColor = Ui.BG
        window.navigationBarColor = Ui.CARD
        bindWifi()

        live = LiveView(this, CameraApi()) { askTrackPerms(it) }
        editor = EditorView(this, { pick.launch("video/*") }, { pickAudio.launch("audio/*") })
        card = CardView(this, CameraApi()) { uri -> editor.load(uri); select(1) }
        devices = DevicesView(this) { list, done -> askPerms(list, done) }
        content = FrameLayout(this)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(Ui.CARD)
        tLive = tab("Direto") { select(0) }
        tCard = tab("Cartão") { select(2) }
        tEdit = tab("Editor") { select(1) }
        tDev = tab("Dispositivos") { select(3) }
        bar.addView(tLive, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(tCard, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(tEdit, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(tDev, LinearLayout.LayoutParams(0, -2, 1f))

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Ui.BG)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bar, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        select(0)
    }

    override fun onStart() {
        super.onStart()
        Trace.log("onStart")
        live.resumeStream()
    }

    override fun onStop() {
        Trace.log("onStop finishing=$isFinishing")
        live.pauseStream()
        super.onStop()
    }

    override fun onDestroy() {
        Trace.log("onDestroy finishing=$isFinishing config=$isChangingConfigurations")
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        Trace.log("onTrimMemory $level")
        super.onTrimMemory(level)
    }

    private fun tab(label: String, onClick: () -> Unit): TextView {
        val t = Ui.text(this, label, 15f, Ui.MUTED, true)
        t.gravity = Gravity.CENTER
        t.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14))
        t.setOnClickListener { onClick() }
        return t
    }

    private fun select(i: Int) {
        val v: View = when (i) { 0 -> live; 2 -> card; 3 -> devices; else -> editor }
        content.removeAllViews()
        content.addView(v, FrameLayout.LayoutParams(-1, -1))
        tLive.setTextColor(if (i == 0) Ui.ACCENT else Ui.MUTED)
        tCard.setTextColor(if (i == 2) Ui.ACCENT else Ui.MUTED)
        tEdit.setTextColor(if (i == 1) Ui.ACCENT else Ui.MUTED)
        tDev.setTextColor(if (i == 3) Ui.ACCENT else Ui.MUTED)
    }

    // O Android tende a largar o Wi-Fi da câmara (sem internet); força o tráfego por ele.
    private fun bindWifi() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        cm.requestNetwork(req, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                cm.bindProcessToNetwork(network)
            }
        })
    }
}
