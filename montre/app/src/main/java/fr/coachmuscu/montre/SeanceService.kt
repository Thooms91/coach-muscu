package fr.coachmuscu.montre

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.media.AudioAttributes
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status

/**
 * Tient la séance en vie écran éteint. Pendant un repos, un verrou processeur garantit
 * que la vibration de fin part à l'heure, même poignet baissé.
 */
class SeanceService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val fin = Runnable { reposFini() }
    private var verrou: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        Memoire.charger(this)
        val now = System.currentTimeMillis()
        when (i?.action) {
            DEMARRER -> Memoire.changer(this) { Etat(debut = now, reposChoisi = it.reposChoisi) }
            REPOS -> {
                val s = i.getIntExtra("s", 90)
                Memoire.changer(this) {
                    if (!it.enSeance) it
                    else it.clore(now).copy(finRepos = now + s * 1000L, dureeRepos = s, series = it.series + 1)
                }
            }
            PLUS -> Memoire.changer(this) {
                if (it.enRepos) it.copy(finRepos = it.finRepos + 15_000, dureeRepos = it.dureeRepos + 15) else it
            }
            PASSER -> Memoire.changer(this) { it.clore(now) }
            ARRETER -> Memoire.changer(this) { Etat(reposChoisi = it.reposChoisi) }
        }
        val e = Memoire.etat.value
        afficher(e)
        if (!e.enSeance) {
            programmer(e)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        programmer(e)
        return START_STICKY
    }

    /** Termine un éventuel repos en cours et compte le temps réellement pris. */
    private fun Etat.clore(now: Long): Etat {
        if (!enRepos) return this
        val pris = (now - (finRepos - dureeRepos * 1000L)).coerceIn(0, dureeRepos * 1000L)
        return copy(finRepos = 0, dureeRepos = 0, reposTotal = reposTotal + pris)
    }

    private fun programmer(e: Etat) {
        main.removeCallbacks(fin)
        verrou?.takeIf { it.isHeld }?.release()
        verrou = null
        if (!e.enRepos) return
        val reste = (e.finRepos - System.currentTimeMillis()).coerceAtLeast(0)
        verrou = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "coachmuscu:repos").apply { acquire(reste + 10_000) }
        main.postDelayed(fin, reste)
    }

    private fun reposFini() {
        vibrer(this)
        Memoire.changer(this) { it.clore(System.currentTimeMillis()) }
        afficher(Memoire.etat.value)
        // le processeur reste éveillé le temps de la vibration
        main.postDelayed({ if (!Memoire.etat.value.enRepos) programmer(Memoire.etat.value) }, 3000)
    }

    private fun afficher(e: Etat) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Séance en cours", NotificationManager.IMPORTANCE_LOW))
        val ouvrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(if (e.enRepos) "Repos" else "Séance en cours")
            .setContentIntent(ouvrir)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
        if (e.enSeance) {
            // rappel sur le cadran : un tap ramène à la séance
            val base = SystemClock.elapsedRealtime() - System.currentTimeMillis()
            val part = if (e.enRepos) Status.TimerPart(e.finRepos + base) else Status.StopwatchPart(e.debut + base)
            OngoingActivity.Builder(applicationContext, ID, b)
                .setStaticIcon(R.drawable.ic_notif)
                .setTouchIntent(ouvrir)
                .setStatus(Status.Builder().addTemplate(if (e.enRepos) "Repos #t#" else "#t#").addPart("t", part).build())
                .build().apply(applicationContext)
        }
        val n: Notification = b.build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        verrou?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        const val DEMARRER = "demarrer"
        const val REPOS = "repos"
        const val PLUS = "plus"
        const val PASSER = "passer"
        const val ARRETER = "arreter"
        const val REPRENDRE = "reprendre"
        private const val CANAL = "seance"
        private const val ID = 1

        fun envoyer(c: Context, action: String, s: Int = 0) {
            c.startForegroundService(Intent(c, SeanceService::class.java).setAction(action).putExtra("s", s))
        }

        /** Trois impulsions franches, déclarées comme une alarme : elles passent aussi en mode silencieux. */
        fun vibrer(c: Context) {
            val v = c.getSystemService(Vibrator::class.java)
            val effet = VibrationEffect.createWaveform(
                longArrayOf(0, 350, 150, 350, 150, 700), intArrayOf(0, 255, 0, 255, 0, 255), -1,
            )
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(effet, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") v.vibrate(effet, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }
}
