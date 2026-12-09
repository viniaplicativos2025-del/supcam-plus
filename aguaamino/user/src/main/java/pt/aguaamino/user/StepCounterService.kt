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
import android.os.Build
import android.os.IBinder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Conta os passos reais do dia usando o pedómetro de hardware (TYPE_STEP_COUNTER),
 * que devolve o total acumulado desde o último arranque do telemóvel. Guardamos uma
 * "baseline" (valor no início do dia local) para calcular só os passos de hoje.
 */
class StepCounterService : Service(), SensorEventListener {
    companion object {
        @Volatile var running = false
    }

    private lateinit var sm: SensorManager
    private var sensor: Sensor? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sm = getSystemService(SENSOR_SERVICE) as SensorManager
        sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("passos", "Contador de passos", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, "passos").setContentTitle("ÁguaAmino")
            .setContentText("A contar os teus passos…").setSmallIcon(R.drawable.ic_launcher).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        else startForeground(2, n)
        if (!running && sensor != null) {
            sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            running = true
        }
        return START_STICKY
    }

    override fun onSensorChanged(e: SensorEvent) {
        val totalDesdeArranque = e.values[0].toDouble()
        val p = getSharedPreferences("aa", MODE_PRIVATE)
        val dia = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (p.getString("passosBaselineDia", "") != dia) {
            p.edit().putString("passosBaselineDia", dia).putFloat("passosBaseline", totalDesdeArranque.toFloat()).apply()
        }
        val baseline = p.getFloat("passosBaseline", totalDesdeArranque.toFloat())
        val hoje = (totalDesdeArranque - baseline).coerceAtLeast(0.0)
        p.edit().putFloat("passos_$dia", hoje.toFloat()).apply()
    }
    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    override fun onDestroy() {
        running = false
        sm.unregisterListener(this)
        super.onDestroy()
    }
}
