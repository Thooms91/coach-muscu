package fr.coachmuscu.montre

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay

private val Orange = Color(0xFFFF6A13)
private val Encre = Color(0xFF121417)
private val Gris = Color(0xFF24282D)
private val Doux = Color(0xFFB4BAC2)

class MainActivity : ComponentActivity() {
    private var veille by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Memoire.charger(this)
        // écran toujours allumé : la montre garde la séance affichée, en version sobre
        lifecycle.addObserver(AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(d: AmbientLifecycleObserver.AmbientDetails) { veille = true }
            override fun onExitAmbient() { veille = false }
        }))
        if (Memoire.etat.value.enSeance) SeanceService.envoyer(this, SeanceService.REPRENDRE)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { App(veille) { on ->
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } }
    }
}

private fun mmss(s: Long) = "%d:%02d".format(s / 60, s % 60)
private fun duree(s: Long) = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else mmss(s)

@Composable
private fun App(veille: Boolean, ecranAllume: (Boolean) -> Unit) {
    val c = LocalContext.current
    val e by Memoire.etat.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var bilan by remember { mutableStateOf(false) }
    var go by remember { mutableStateOf(false) }
    var enReposAvant by remember { mutableStateOf(e.finRepos) }

    LaunchedEffect(veille, e.enRepos, e.enSeance) {
        while (true) { now = System.currentTimeMillis(); delay(if (veille) 1000L else if (e.enRepos) 50L else 200L) }
    }
    LaunchedEffect(e.enRepos) { ecranAllume(e.enRepos) }
    // repos mené à son terme (et non passé) : message bref
    LaunchedEffect(e.finRepos) {
        val fini = enReposAvant > 0 && e.finRepos == 0L && System.currentTimeMillis() >= enReposAvant - 100
        enReposAvant = e.finRepos
        if (fini && e.enSeance) { go = true; delay(3500) }
        go = false
    }

    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val ecoule = ((now - e.debut) / 1000).coerceAtLeast(0)
        when {
            veille && e.enSeance -> Veille(e, now, ecoule)
            !e.enSeance -> Accueil(e) { bilan = false; SeanceService.envoyer(c, SeanceService.DEMARRER) }
            e.enRepos -> Repos(e, now, ecoule, c)
            bilan -> Fin(e, ecoule, { bilan = false }) { bilan = false; SeanceService.envoyer(c, SeanceService.ARRETER) }
            go -> { Anneau(1f); Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T("C’est reparti", 26.sp, Color.White, FontWeight.ExtraBold); T("Série ${e.series + 1}", 16.sp, Orange) } }
            else -> Seance(e, ecoule, c) { bilan = true }
        }
    }
}

@Composable
private fun T(t: String, s: TextUnit, col: Color = Color.White, w: FontWeight = FontWeight.SemiBold, m: Modifier = Modifier) =
    Text(t, m, style = TextStyle(color = col, fontSize = s, fontWeight = w, fontFeatureSettings = "tnum"), maxLines = 1)

@Composable
private fun Bouton(t: String, l: Dp, h: Dp, fond: Color = Gris, col: Color = Color.White, s: TextUnit = 15.sp, dit: String = t, clic: () -> Unit) =
    Box(Modifier.size(l, h).clip(CircleShape).background(fond).clickable(onClick = clic).semantics { contentDescription = dit },
        contentAlignment = Alignment.Center) { T(t, s, col, FontWeight.Bold) }

@Composable
private fun Anneau(part: Float) = Canvas(Modifier.fillMaxSize().padding(5.dp)) {
    val e = 8.dp.toPx()
    val o = Offset(e / 2, e / 2)
    val t = Size(size.width - e, size.height - e)
    drawArc(Gris, 0f, 360f, false, o, t, style = Stroke(e))
    drawArc(Orange, -90f, 360f * part.coerceIn(0f, 1f), false, o, t, style = Stroke(e, cap = StrokeCap.Round))
}

@Composable
private fun Accueil(e: Etat, demarrer: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    T("Coach muscu", 22.sp, w = FontWeight.ExtraBold)
    T("Repos réglé sur ${mmss(e.reposChoisi.toLong())}", 14.sp, Doux, FontWeight.Medium, Modifier.padding(top = 4.dp, bottom = 18.dp))
    Bouton("Démarrer", 156.dp, 58.dp, Orange, Encre, 21.sp, "Démarrer la séance", demarrer)
}

@Composable
private fun Seance(e: Etat, ecoule: Long, c: Context, finir: () -> Unit) {
    fun regler(d: Int) = Memoire.changer(c) { it.copy(reposChoisi = (it.reposChoisi + d).coerceIn(15, 600)) }
    val focus = remember { FocusRequester() }
    var cumul by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        // la lunette tactile ou la couronne règle le repos par pas de 15 s
        Modifier.fillMaxSize().onRotaryScrollEvent {
            cumul += it.verticalScrollPixels
            if (kotlin.math.abs(cumul) > 60) { regler(if (cumul > 0) 15 else -15); cumul = 0f }
            true
        }.focusRequester(focus).focusable().padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        T(if (e.series == 0) "Séance" else if (e.series == 1) "1 série" else "${e.series} séries", 15.sp, Doux, FontWeight.Medium)
        T(duree(ecoule), if (ecoule >= 3600) 36.sp else 42.sp, w = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Bouton("−", 40.dp, 50.dp, s = 22.sp, dit = "Repos plus court") { regler(-15) }
            Bouton("Repos ${mmss(e.reposChoisi.toLong())}", 122.dp, 54.dp, Orange, Encre, 19.sp) {
                SeanceService.envoyer(c, SeanceService.REPOS, e.reposChoisi) }
            Bouton("+", 40.dp, 50.dp, s = 22.sp, dit = "Repos plus long") { regler(15) }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Bouton("Superset 0:20", 104.dp, 40.dp, s = 14.sp) { SeanceService.envoyer(c, SeanceService.REPOS, 20) }
            Bouton("Fin", 46.dp, 40.dp, s = 14.sp, dit = "Terminer la séance", clic = finir)
        }
    }
}

@Composable
private fun Repos(e: Etat, now: Long, ecoule: Long, c: Context) {
    val reste = (e.finRepos - now).coerceAtLeast(0)
    Anneau(reste / (e.dureeRepos * 1000f))
    Column(Modifier.padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T("Repos · série ${e.series} faite", 14.sp, Doux, FontWeight.Medium)
        T(mmss((reste + 999) / 1000), 54.sp, w = FontWeight.ExtraBold)
        T("Séance ${duree(ecoule)}", 14.sp, Doux, FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Bouton("+15 s", 62.dp, 42.dp, dit = "Ajouter 15 secondes") { SeanceService.envoyer(c, SeanceService.PLUS) }
            Bouton("Passer", 72.dp, 42.dp) { SeanceService.envoyer(c, SeanceService.PASSER) }
        }
    }
}

@Composable
private fun Fin(e: Etat, ecoule: Long, retour: () -> Unit, terminer: () -> Unit) =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        T("Terminer ?", 15.sp, Doux, FontWeight.Medium)
        T(duree(ecoule), 42.sp, w = FontWeight.ExtraBold)
        T("${e.series} série${if (e.series > 1) "s" else ""} · repos ${mmss(e.reposTotal / 1000)}", 14.sp, Doux, FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        Bouton("Terminer", 150.dp, 48.dp, Orange, Encre, 18.sp, clic = terminer)
        Spacer(Modifier.height(6.dp))
        Bouton("Continuer", 112.dp, 42.dp, clic = retour)
    }

/** Affichage permanent : peu de pixels allumés, minutes seulement (la montre rafraîchit une fois par minute). */
@Composable
private fun Veille(e: Etat, now: Long, ecoule: Long) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    if (e.enRepos) {
        T("Repos jusqu’à", 16.sp, Doux, FontWeight.Normal)
        T(android.text.format.DateFormat.format("HH:mm:ss", e.finRepos).toString(), 38.sp, w = FontWeight.Normal)
    } else {
        T("Séance", 16.sp, Doux, FontWeight.Normal)
        T("${ecoule / 60} min", 44.sp, w = FontWeight.Normal)
    }
}
