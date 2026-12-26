package com.jpnlnx.ct.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import android.Manifest
import android.content.Context
import android.os.Build
import com.jpnlnx.ct.data.LanguageCompat
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.jpnlnx.ct.R
import com.jpnlnx.ct.data.ThemeMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.jpnlnx.ct.workout.WorkoutEngine
import com.jpnlnx.ct.workout.WorkoutService

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val notificationPermission =
        registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }

    /** Langue dans laquelle cet écran a été créé (avant Android 13, l'écran se recrée quand elle change). */
    private var createdLanguage: String? = null

    override fun attachBaseContext(newBase: Context) {
        createdLanguage = LanguageCompat.storedTag(newBase)
        super.attachBaseContext(LanguageCompat.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Séance coupée net (appli tuée par Android ou plantée) : reprise là où elle en était, en pause.
        if (savedInstanceState == null) WorkoutService.resumeIfInterrupted(this)
        setContent {
            val app by vm.app.collectAsStateWithLifecycle()
            // Avant Android 13, Android ne recrée pas l'écran au changement de langue : on le fait ici.
            LaunchedEffect(app.language) {
                if (LanguageCompat.legacy && LanguageCompat.storedTag(this@MainActivity) != createdLanguage) recreate()
            }
            val dark = when (app.theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.AUTO -> isSystemInDarkTheme()
            }
            // Barres système assorties au thème choisi dans l'appli.
            LaunchedEffect(dark) {
                val bar = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            CtTheme(app.theme) {
                val chosen by vm.languageChosen.collectAsStateWithLifecycle()
                val tutorialSeen by vm.tutorialSeen.collectAsStateWithLifecycle()
                if (!chosen) {
                    LanguageScreen(vm)
                } else if (!tutorialSeen) {
                    TutorialScreen(onDone = vm::finishTutorial)
                } else {
                    CtNavigation(vm, requestNotifications = {
                        // Avant Android 13, les notifications sont permises sans demande.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    })
                }
            }
        }
    }
}

object Routes {
    const val HOME = "home"
    const val PREVIEW = "preview"
    const val SESSION = "session"
    const val END = "end"
    const val TRACKING = "tracking"
    const val EXERCISES = "exercises"
    const val SOURCES = "sources"
    const val SETTINGS = "settings"
    const val TOO_HARD = "tooHard"
    const val DATA = "data"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, R.string.tab_home, Icons.Filled.Home),
    Tab(Routes.TRACKING, R.string.tab_tracking, Icons.Filled.DateRange),
    Tab(Routes.EXERCISES, R.string.tab_exercises, Icons.AutoMirrored.Filled.List),
    Tab(Routes.SOURCES, R.string.tab_sources, Icons.Filled.Info),
)

@Composable
fun CtNavigation(vm: MainViewModel, requestNotifications: () -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    val engine by WorkoutEngine.state.collectAsStateWithLifecycle()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }
    // Retour dans l'application pendant une séance : on réaffiche le chrono ; à la fin, le résumé.
    LaunchedEffect(engine.running, engine.finished, route) {
        if (route == null) return@LaunchedEffect
        if (engine.running && route != Routes.SESSION) nav.navigate(Routes.SESSION) { launchSingleTop = true }
        if (engine.finished && route == Routes.SESSION) {
            nav.navigate(Routes.END) { popUpTo(Routes.HOME); launchSingleTop = true }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (route in tabs.map { it.route }) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { nav.goToTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            // Très grand texte : libellé sur une ligne, taille plafonnée à 150 % (au-delà, « Exercices »
                            // se coupait en « Exercic / es »).
                            label = {
                                val scale = LocalDensity.current.fontScale
                                Text(
                                    stringResource(tab.label),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = if (scale > 1.5f) (12f * 1.5f / scale).sp else TextUnit.Unspecified,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primaryContainer),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.HOME, modifier = Modifier.padding(padding)) {
            composable(Routes.HOME) {
                HomeScreen(vm, onGenerated = { nav.navigate(Routes.PREVIEW) }, onSettings = { nav.navigate(Routes.SETTINGS) })
            }
            composable(Routes.PREVIEW) {
                PreviewScreen(vm, onBack = { nav.popBackStack() }, onStart = {
                    requestNotifications()
                    vm.start()
                    nav.navigate(Routes.SESSION) { launchSingleTop = true }
                })
            }
            composable(Routes.SESSION) { SessionScreen(vm) }
            composable(Routes.END) {
                EndScreen(vm, onHome = {
                    WorkoutEngine.reset()
                    nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
                })
            }
            composable(Routes.TRACKING) { TrackingScreen(vm, onRelaunch = { nav.navigate(Routes.PREVIEW) }) }
            composable(Routes.EXERCISES) { ExercisesScreen(vm) }
            composable(Routes.SOURCES) { SourcesScreen(vm) }
            composable(Routes.SETTINGS) {
                SettingsScreen(vm, onBack = { nav.popBackStack() }, onTooHard = { nav.navigate(Routes.TOO_HARD) }, onData = { nav.navigate(Routes.DATA) })
            }
            composable(Routes.DATA) { DataScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Routes.TOO_HARD) { TooHardScreen(vm, onBack = { nav.popBackStack() }) }
        }
    }
}

private fun NavHostController.goToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
