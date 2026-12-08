package pt.aguaamino.user

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import kotlin.random.Random

class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION = "pt.aguaamino.user.LEMBRETE"
        const val REQ = 100
        val FRASES = listOf(
            "Já bebeste água hoje? 💧", "Água fresquinha! 🥤", "Os teus rins agradecem! 🫘",
            "Hidrata-te, campeão! 🏆", "Um copinho agora? 😉", "O teu bichinho tem sede! 🥺"
        )

        fun agendar(ctx: Context) {
            val prefs = ctx.getSharedPreferences("aa", Context.MODE_PRIVATE)
            val inicio = prefs.getInt("lembreteInicio", 8)
            val fim = prefs.getInt("lembreteFim", 22)
            val intervaloMin = prefs.getInt("lembreteIntervalo", 60)
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = pendingIntent(ctx)
            am.cancel(pi)
            if (!prefs.getBoolean("lembreteOn", true)) return
            val intervaloMs = intervaloMin * 60_000L
            val primeiro = SystemClock.elapsedRealtime() + intervaloMs
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, primeiro, intervaloMs, pi)
            prefs.edit().putInt("lembreteJanelaIni", inicio).putInt("lembreteJanelaFim", fim).apply()
        }

        fun cancelar(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(pendingIntent(ctx))
        }

        private fun pendingIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION)
            return PendingIntent.getBroadcast(ctx, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            agendar(ctx); return
        }
        val prefs = ctx.getSharedPreferences("aa", Context.MODE_PRIVATE)
        val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val ini = prefs.getInt("lembreteJanelaIni", 8)
        val fim = prefs.getInt("lembreteJanelaFim", 22)
        val dentro = if (ini <= fim) h in ini until fim else h >= ini || h < fim
        if (!dentro) return

        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("lembretes", "Lembretes de água", NotificationManager.IMPORTANCE_DEFAULT))
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val texto = FRASES[Random.nextInt(FRASES.size)]
        val n = Notification.Builder(ctx, "lembretes")
            .setContentTitle("ÁguaAmino").setContentText(texto)
            .setSmallIcon(R.drawable.ic_launcher).setContentIntent(abrir)
            .setAutoCancel(true).build()
        nm.notify(42, n)
    }
}
