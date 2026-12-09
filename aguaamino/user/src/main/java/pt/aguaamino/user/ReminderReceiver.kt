package pt.aguaamino.user

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.SystemClock
import kotlin.random.Random

class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION = "pt.aguaamino.user.LEMBRETE"
        const val REQ = 100
        const val ACTION_BRINCAR = "pt.aguaamino.user.LEMBRETE_BRINCAR"
        const val REQ_BRINCAR = 101
        const val ACTION_REFEICAO = "pt.aguaamino.user.LEMBRETE_REFEICAO"
        const val REQ_REFEICAO_BASE = 200
        const val MAX_REFEICOES = 6
        val FRASES = listOf(
            "Já bebeste água hoje? 💧", "Água fresquinha! 🥤", "Os teus rins agradecem! 🫘",
            "Hidrata-te, campeão! 🏆", "Um copinho agora? 😉", "O teu bichinho tem sede! 🥺"
        )
        val FRASES_BRINCAR = listOf(
            "O teu bichinho quer brincar! 🐾", "Hora de umas festinhas! 🤗", "Ele(a) tem saudades tuas! 🥰",
            "Um miminho ao teu pet? 💕", "Brinca um bocadinho com ele(a)! 🎾"
        )
        val FRASES_REFEICAO = listOf(
            "Hora da refeição! 🍽️", "Já comeste? Regista aqui! 🥗", "O teu bichinho também tem fome! 🍖",
            "Mantém a rotina alimentar! 🍲", "Hora de uma pausa para comer! 🍴"
        )

        fun agendar(ctx: Context) {
            val prefs = ctx.getSharedPreferences("aa", Context.MODE_PRIVATE)
            val inicio = prefs.getInt("lembreteInicio", 8)
            val fim = prefs.getInt("lembreteFim", 22)
            val intervaloMin = prefs.getInt("lembreteIntervalo", 60)
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = pendingIntent(ctx)
            am.cancel(pi)
            prefs.edit().putInt("lembreteJanelaIni", inicio).putInt("lembreteJanelaFim", fim).apply()
            if (!prefs.getBoolean("lembreteOn", true)) return
            val intervaloMs = intervaloMin * 60_000L
            val primeiro = SystemClock.elapsedRealtime() + intervaloMs
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, primeiro, intervaloMs, pi)
        }

        fun cancelar(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(pendingIntent(ctx))
        }

        fun agendarBrincar(ctx: Context) {
            val prefs = ctx.getSharedPreferences("aa", Context.MODE_PRIVATE)
            val inicio = prefs.getInt("lembreteInicio", 8)
            val fim = prefs.getInt("lembreteFim", 22)
            val intervaloMin = prefs.getInt("lembretePetIntervalo", 90)
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = pendingIntentBrincar(ctx)
            am.cancel(pi)
            prefs.edit().putInt("lembreteJanelaIni", inicio).putInt("lembreteJanelaFim", fim).apply()
            if (!prefs.getBoolean("lembretePetOn", true) || !prefs.getBoolean("petAtivo", true)) return
            val intervaloMs = intervaloMin * 60_000L
            val primeiro = SystemClock.elapsedRealtime() + intervaloMs
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME, primeiro, intervaloMs, pi)
        }

        fun cancelarBrincar(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(pendingIntentBrincar(ctx))
        }

        fun agendarRefeicoes(ctx: Context) {
            val prefs = ctx.getSharedPreferences("aa", Context.MODE_PRIVATE)
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            for (idx in 0 until MAX_REFEICOES) am.cancel(pendingIntentRefeicao(ctx, idx))
            if (!prefs.getBoolean("lembreteRefOn", true)) return
            val horas = prefs.getString("refeicoesHoras", "08:00,11:00,13:30,16:30,20:00") ?: ""
            horas.split(",").map { it.trim() }.filter { it.matches(Regex("\\d{1,2}:\\d{2}")) }
                .take(MAX_REFEICOES).forEachIndexed { idx, hm ->
                    val (hh, mm) = hm.split(":").map { it.toInt() }
                    val cal = java.util.Calendar.getInstance()
                    cal.set(java.util.Calendar.HOUR_OF_DAY, hh)
                    cal.set(java.util.Calendar.MINUTE, mm)
                    cal.set(java.util.Calendar.SECOND, 0)
                    if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                    am.setRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, pendingIntentRefeicao(ctx, idx))
                }
        }

        fun cancelarRefeicoes(ctx: Context) {
            val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            for (idx in 0 until MAX_REFEICOES) am.cancel(pendingIntentRefeicao(ctx, idx))
        }

        private fun pendingIntentRefeicao(ctx: Context, idx: Int): PendingIntent {
            val i = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_REFEICAO)
            return PendingIntent.getBroadcast(ctx, REQ_REFEICAO_BASE + idx, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun pendingIntent(ctx: Context): PendingIntent {
            val i = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION)
            return PendingIntent.getBroadcast(ctx, REQ, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun pendingIntentBrincar(ctx: Context): PendingIntent {
            val i = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_BRINCAR)
            return PendingIntent.getBroadcast(ctx, REQ_BRINCAR, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun criarCanal(nm: NotificationManager, id: String, nome: String) {
            val canal = NotificationChannel(id, nome, NotificationManager.IMPORTANCE_HIGH)
            canal.enableVibration(true)
            canal.vibrationPattern = longArrayOf(0, 250, 150, 250)
            canal.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
            )
            nm.createNotificationChannel(canal)
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            agendar(ctx); agendarBrincar(ctx); agendarRefeicoes(ctx)
            val semPermissaoPassos = android.os.Build.VERSION.SDK_INT >= 29 &&
                ctx.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) != android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!semPermissaoPassos) {
                androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, StepCounterService::class.java))
            }
            return
        }
        val prefs = ctx.getSharedPreferences("aa", Context.MODE_PRIVATE)
        val refeicao = intent.action == ACTION_REFEICAO
        if (!refeicao) {
            val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val ini = prefs.getInt("lembreteJanelaIni", 8)
            val fim = prefs.getInt("lembreteJanelaFim", 22)
            val dentro = if (ini <= fim) h in ini until fim else h >= ini || h < fim
            if (!dentro) return
        }

        val nm = ctx.getSystemService(NotificationManager::class.java)
        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val brincar = intent.action == ACTION_BRINCAR
        if (brincar && !prefs.getBoolean("petAtivo", true)) return
        if (refeicao && !prefs.getBoolean("lembreteRefOn", true)) return
        val canalId = if (brincar) "lembretes_brincar" else if (refeicao) "lembretes_refeicao" else "lembretes"
        criarCanal(nm, canalId, if (brincar) "Lembretes de brincar com o pet" else if (refeicao) "Lembretes de refeição" else "Lembretes de água")
        val frases = if (brincar) FRASES_BRINCAR else if (refeicao) FRASES_REFEICAO else FRASES
        val texto = frases[Random.nextInt(frases.size)]
        val n = Notification.Builder(ctx, canalId)
            .setContentTitle("ÁguaAmino").setContentText(texto)
            .setSmallIcon(R.drawable.ic_launcher).setContentIntent(abrir)
            .setAutoCancel(true).build()
        nm.notify(if (brincar) 43 else if (refeicao) 44 else 42, n)
    }
}
