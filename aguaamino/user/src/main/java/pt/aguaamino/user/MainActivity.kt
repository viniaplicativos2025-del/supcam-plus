package pt.aguaamino.user

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var pendingUid: String? = null
    private var geoCb: GeolocationPermissions.Callback? = null
    private var geoOrigin: String? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.addJavascriptInterface(Bridge(), "Android")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(r.url)
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onJsAlert(v: WebView, url: String, msg: String, res: JsResult): Boolean {
                AlertDialog.Builder(this@MainActivity).setMessage(msg)
                    .setPositiveButton("OK") { _, _ -> res.confirm() }.setOnCancelListener { res.confirm() }.show()
                return true
            }
            override fun onJsConfirm(v: WebView, url: String, msg: String, res: JsResult): Boolean {
                AlertDialog.Builder(this@MainActivity).setMessage(msg)
                    .setPositiveButton("OK") { _, _ -> res.confirm() }
                    .setNegativeButton("Cancelar") { _, _ -> res.cancel() }
                    .setOnCancelListener { res.cancel() }.show()
                return true
            }
            override fun onGeolocationPermissionsShowPrompt(origin: String, cb: GeolocationPermissions.Callback) {
                if (hasLoc()) cb.invoke(origin, true, false)
                else { geoCb = cb; geoOrigin = origin; askPerms() }
            }
        }
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        ReminderReceiver.agendar(this)
        ReminderReceiver.agendarBrincar(this)
        ReminderReceiver.agendarRefeicoes(this)
        ReminderReceiver.agendarComidaPet(this)
        startStepService()
        if (Build.VERSION.SDK_INT >= 29 && !hasActivityRecognition()) requestPermissions(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), 2)
    }

    private fun hasLoc() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    private fun hasActivityRecognition() =
        Build.VERSION.SDK_INT < 29 || checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    private fun startStepService() {
        if (Build.VERSION.SDK_INT < 29 || hasActivityRecognition()) {
            ContextCompat.startForegroundService(this, Intent(this, StepCounterService::class.java))
        }
    }

    private fun askPerms() {
        val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(p.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (code == 2) { startStepService(); return }
        val ok = hasLoc()
        geoCb?.invoke(geoOrigin, ok, false); geoCb = null
        val uid = pendingUid; pendingUid = null
        if (ok && uid != null) begin(uid)
    }

    private fun begin(uid: String) {
        ContextCompat.startForegroundService(this, Intent(this, TrackService::class.java).putExtra("uid", uid))
    }

    inner class Bridge {
        @JavascriptInterface fun startTrack(uid: String) {
            runOnUiThread { if (hasLoc()) begin(uid) else { pendingUid = uid; askPerms() } }
        }
        @JavascriptInterface fun stopTrack() {
            runOnUiThread { startService(Intent(this@MainActivity, TrackService::class.java).setAction("stop")) }
        }
        @JavascriptInterface fun getKm(dia: String): Double =
            getSharedPreferences("aa", MODE_PRIVATE).getFloat("km_$dia", 0f).toDouble()
        @JavascriptInterface fun isTracking(): Boolean = TrackService.running
        @JavascriptInterface fun getPassos(dia: String): Double =
            getSharedPreferences("aa", MODE_PRIVATE).getFloat("passos_$dia", -1f).toDouble()
        @JavascriptInterface fun getPontos(dia: String): String =
            getSharedPreferences("aa", MODE_PRIVATE).getString("pontos_$dia", "[]") ?: "[]"
        @JavascriptInterface fun getLembretes(): String {
            val p = getSharedPreferences("aa", MODE_PRIVATE)
            return org.json.JSONObject()
                .put("on", p.getBoolean("lembreteOn", true))
                .put("inicio", p.getInt("lembreteInicio", 8))
                .put("fim", p.getInt("lembreteFim", 22))
                .put("intervalo", p.getInt("lembreteIntervalo", 60))
                .toString()
        }
        @JavascriptInterface fun setLembretes(on: Boolean, inicio: Int, fim: Int, intervaloMin: Int) {
            getSharedPreferences("aa", MODE_PRIVATE).edit()
                .putBoolean("lembreteOn", on).putInt("lembreteInicio", inicio)
                .putInt("lembreteFim", fim).putInt("lembreteIntervalo", intervaloMin).apply()
            runOnUiThread { ReminderReceiver.agendar(this@MainActivity) }
        }
        @JavascriptInterface fun getLembretesPet(): String {
            val p = getSharedPreferences("aa", MODE_PRIVATE)
            return org.json.JSONObject()
                .put("on", p.getBoolean("lembretePetOn", true))
                .put("intervalo", p.getInt("lembretePetIntervalo", 90))
                .put("petAtivo", p.getBoolean("petAtivo", true))
                .toString()
        }
        @JavascriptInterface fun setLembretesPet(on: Boolean, intervaloMin: Int) {
            getSharedPreferences("aa", MODE_PRIVATE).edit()
                .putBoolean("lembretePetOn", on).putInt("lembretePetIntervalo", intervaloMin).apply()
            runOnUiThread { ReminderReceiver.agendarBrincar(this@MainActivity) }
        }
        @JavascriptInterface fun getLembretesRef(): String {
            val p = getSharedPreferences("aa", MODE_PRIVATE)
            return org.json.JSONObject().put("on", p.getBoolean("lembreteRefOn", true)).toString()
        }
        @JavascriptInterface fun setLembretesRef(on: Boolean, horasCsv: String) {
            getSharedPreferences("aa", MODE_PRIVATE).edit()
                .putBoolean("lembreteRefOn", on).putString("refeicoesHoras", horasCsv).apply()
            runOnUiThread { ReminderReceiver.agendarRefeicoes(this@MainActivity) }
        }
        @JavascriptInterface fun getLembretesComidaPet(): String {
            val p = getSharedPreferences("aa", MODE_PRIVATE)
            return org.json.JSONObject()
                .put("on", p.getBoolean("lembreteComidaPetOn", true))
                .put("intervalo", p.getInt("lembreteComidaPetIntervalo", 120))
                .toString()
        }
        @JavascriptInterface fun setLembretesComidaPet(on: Boolean, intervaloMin: Int) {
            getSharedPreferences("aa", MODE_PRIVATE).edit()
                .putBoolean("lembreteComidaPetOn", on).putInt("lembreteComidaPetIntervalo", intervaloMin).apply()
            runOnUiThread { ReminderReceiver.agendarComidaPet(this@MainActivity) }
        }
        @JavascriptInterface fun setPetAtivo(ativo: Boolean) {
            getSharedPreferences("aa", MODE_PRIVATE).edit().putBoolean("petAtivo", ativo).apply()
            runOnUiThread {
                if (ativo) { ReminderReceiver.agendarBrincar(this@MainActivity); ReminderReceiver.agendarComidaPet(this@MainActivity) }
                else { ReminderReceiver.cancelarBrincar(this@MainActivity); ReminderReceiver.cancelarComidaPet(this@MainActivity) }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
