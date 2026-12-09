package pt.aguaamino.user

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class TrackService : Service(), LocationListener, SensorEventListener {
    companion object {
        @Volatile var running = false
        const val SB_URL = "https://xomajezlwlbprcvrzdum.supabase.co"
        const val SB_KEY = "sb_publishable_Ki_Iwrl8GDkznUFxU6JgJQ_k4w428zO"
        const val IDLE_MS = 8000L
        const val MAX_PONTOS_GUARDADOS = 4000
    }

    private lateinit var lm: LocationManager
    private lateinit var sm: SensorManager
    private var acel: Sensor? = null
    private val buf = ArrayList<Triple<Double, Double, Long>>()
    private var last: Location? = null
    private val io = Executors.newSingleThreadExecutor()
    private var uid: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private var ultMovimento = 0L
    private var gpsAtivo = false
    private val verificarParado = object : Runnable {
        override fun run() {
            if (gpsAtivo && System.currentTimeMillis() - ultMovimento > IDLE_MS) pausarGPS()
            handler.postDelayed(this, 2000L)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(LOCATION_SERVICE) as LocationManager
        sm = getSystemService(SENSOR_SERVICE) as SensorManager
        acel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }

    override fun onSensorChanged(e: SensorEvent) {
        val mag = Math.sqrt((e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]).toDouble())
        if (Math.abs(mag - 9.8) > 1.8) {
            ultMovimento = System.currentTimeMillis()
            if (!gpsAtivo) retomarGPS()
        }
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    private fun retomarGPS() {
        if (gpsAtivo) return
        gpsAtivo = true
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 3000L, 3f, this, Looper.getMainLooper())
        } catch (e: SecurityException) {}
    }
    private fun pausarGPS() {
        if (!gpsAtivo) return
        gpsAtivo = false
        lm.removeUpdates(this)
    }

    private fun guardarPonto(lat: Double, lon: Double) {
        val p = getSharedPreferences("aa", MODE_PRIVATE)
        val dia = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val chave = "pontos_$dia"
        val arr = try { JSONArray(p.getString(chave, "[]")) } catch (e: Exception) { JSONArray() }
        arr.put(JSONObject().put("lat", lat).put("lon", lon))
        val recortado = if (arr.length() > MAX_PONTOS_GUARDADOS) {
            val novo = JSONArray()
            for (idx in (arr.length() - MAX_PONTOS_GUARDADOS) until arr.length()) novo.put(arr.get(idx))
            novo
        } else arr
        p.edit().putString(chave, recortado.toString()).apply()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val prefs = getSharedPreferences("aa", MODE_PRIVATE)
        uid = i?.getStringExtra("uid") ?: prefs.getString("uid", null)
        if (uid == null) { stopSelf(); return START_NOT_STICKY }
        prefs.edit().putString("uid", uid).apply()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("track", "Percurso", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "track").setContentTitle("ÁguaAmino")
            .setContentText("A gravar o percurso…").setSmallIcon(R.drawable.ic_launcher).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, n)
        if (!running) {
            ultMovimento = System.currentTimeMillis()
            try {
                retomarGPS()
            } catch (e: SecurityException) { stopSelf(); return START_NOT_STICKY }
            acel?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            handler.postDelayed(verificarParado, 2000L)
            running = true
        }
        return START_STICKY
    }

    override fun onLocationChanged(loc: Location) {
        if (loc.hasAccuracy() && loc.accuracy > 50f) return
        last?.let { l ->
            val d = l.distanceTo(loc)
            if (d < 200f) {
                val p = getSharedPreferences("aa", MODE_PRIVATE)
                val key = "km_" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                p.edit().putFloat(key, p.getFloat(key, 0f) + d / 1000f).apply()
            }
        }
        last = loc
        synchronized(buf) { buf.add(Triple(loc.latitude, loc.longitude, System.currentTimeMillis())) }
        guardarPonto(loc.latitude, loc.longitude)
        if (synchronized(buf) { buf.size } >= 5) flush()
    }

    private fun flush() {
        val u = uid ?: return
        val lote = synchronized(buf) { val c = ArrayList(buf); buf.clear(); c }
        if (lote.isEmpty()) return
        io.execute {
            if (!post(u, lote)) synchronized(buf) { buf.addAll(0, lote) }
        }
    }

    private fun post(u: String, lote: List<Triple<Double, Double, Long>>): Boolean {
        return try {
            for (part in lote.chunked(400)) {
                val arr = JSONArray()
                part.forEach { arr.put(JSONObject().put("lat", it.first).put("lon", it.second).put("ts", it.third)) }
                val body = JSONObject().put("p_uid", u).put("p_pontos", arr).toString()
                val c = URL("$SB_URL/rest/v1/rpc/agua_pontos").openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 10000; c.readTimeout = 10000
                c.setRequestProperty("apikey", SB_KEY); c.setRequestProperty("Authorization", "Bearer $SB_KEY")
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
                val ok = c.responseCode in 200..299
                c.disconnect()
                if (!ok) return false
            }
            true
        } catch (e: Exception) { false }
    }

    override fun onDestroy() {
        running = false
        lm.removeUpdates(this)
        sm.unregisterListener(this)
        handler.removeCallbacks(verificarParado)
        flush()
        io.shutdown()
        super.onDestroy()
    }
}
