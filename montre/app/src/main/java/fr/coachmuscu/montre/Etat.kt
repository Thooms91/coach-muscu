package fr.coachmuscu.montre

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Tout l'état de la séance. Les instants sont en heure système (ms), 0 = inactif. */
data class Etat(
    val debut: Long = 0,
    val finRepos: Long = 0,
    val dureeRepos: Int = 0,      // repos en cours, en secondes
    val series: Int = 0,
    val reposTotal: Long = 0,     // ms de repos déjà pris
    val reposChoisi: Int = 90,    // réglage, conservé d'une séance à l'autre
) {
    val enSeance get() = debut > 0
    val enRepos get() = finRepos > 0
}

/** Conserve l'état sur la montre : la séance survit à une fermeture de l'app ou à un redémarrage. */
object Memoire {
    private val flux = MutableStateFlow(Etat())
    val etat: StateFlow<Etat> = flux
    private var charge = false
    private const val MAX = 6 * 3600_000L // au-delà, une séance oubliée est abandonnée

    fun charger(c: Context) {
        if (charge) return
        charge = true
        val p = prefs(c)
        val e = Etat(
            p.getLong("debut", 0), p.getLong("finRepos", 0), p.getInt("dureeRepos", 0),
            p.getInt("series", 0), p.getLong("reposTotal", 0), p.getInt("reposChoisi", 90),
        )
        val now = System.currentTimeMillis()
        flux.value = when {
            e.enSeance && now - e.debut !in 0..MAX -> Etat(reposChoisi = e.reposChoisi)
            e.enRepos && e.finRepos <= now ->
                e.copy(finRepos = 0, dureeRepos = 0, reposTotal = e.reposTotal + e.dureeRepos * 1000L)
            else -> e
        }
    }

    fun changer(c: Context, f: (Etat) -> Etat) {
        charger(c)
        val e = f(flux.value)
        flux.value = e
        prefs(c).edit().putLong("debut", e.debut).putLong("finRepos", e.finRepos).putInt("dureeRepos", e.dureeRepos)
            .putInt("series", e.series).putLong("reposTotal", e.reposTotal).putInt("reposChoisi", e.reposChoisi).apply()
    }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("seance", Context.MODE_PRIVATE)
}
