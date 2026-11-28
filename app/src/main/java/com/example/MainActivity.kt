package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.GameRepository
import com.example.data.model.UiState
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.screens.AdventureGameScreen
import com.example.ui.screens.BlitzGameScreen
import com.example.ui.screens.DictionaryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.KatlaGameScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.RangkaiKataTheme
import com.example.ui.viewmodel.GameViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_HOME = "home"
const val ROUTE_DICTIONARY = "dictionary"
const val ROUTE_PROFILE = "profile"
const val ROUTE_ADVENTURE = "adventure"
const val ROUTE_BLITZ = "blitz"
const val ROUTE_KATLA = "katla"

private data class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RangkaiKataTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: "Pemain Kata"
        key(uid) {
            AuthenticatedAppShell(
                currentUserId = uid,
                initialDisplayName = displayName,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    initialDisplayName: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GameViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GameViewModel(
                    repository = GameRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val adventureState by viewModel.adventureState.collectAsStateWithLifecycle()
    val blitzState by viewModel.blitzState.collectAsStateWithLifecycle()
    val katlaState by viewModel.katlaState.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(syncError) {
        syncError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSyncError()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME

    val topDestinations = remember {
        listOf(
            TopDestination(
                route = ROUTE_HOME,
                labelRes = R.string.nav_play,
                selectedIcon = Icons.Rounded.SportsEsports,
                unselectedIcon = Icons.Outlined.SportsEsports
            ),
            TopDestination(
                route = ROUTE_DICTIONARY,
                labelRes = R.string.nav_dictionary,
                selectedIcon = Icons.Rounded.Book,
                unselectedIcon = Icons.Outlined.Book
            ),
            TopDestination(
                route = ROUTE_PROFILE,
                labelRes = R.string.nav_profile,
                selectedIcon = Icons.Rounded.Person,
                unselectedIcon = Icons.Outlined.Person
            )
        )
    }

    val showTopLevelNav = currentRoute in setOf(ROUTE_HOME, ROUTE_DICTIONARY, ROUTE_PROFILE)
    val profile = (profileState as? UiState.Success)?.data

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                profileState = profileState,
                                onPlayAdventure = { levelNumber ->
                                    viewModel.startAdventureLevel(levelNumber)
                                    navController.navigate(ROUTE_ADVENTURE)
                                },
                                onPlayBlitz = {
                                    viewModel.resetBlitzToReady()
                                    navController.navigate(ROUTE_BLITZ)
                                },
                                onPlayKatla = {
                                    navController.navigate(ROUTE_KATLA)
                                }
                            )
                        }

                        composable(ROUTE_DICTIONARY) {
                            DictionaryScreen(profileState = profileState)
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                profileState = profileState,
                                sessionsState = sessionsState,
                                onSignOut = {
                                    signOut(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut
                                    )
                                }
                            )
                        }

                        composable(ROUTE_ADVENTURE) {
                            AdventureGameScreen(
                                state = adventureState,
                                totalScore = profile?.totalScore ?: 0L,
                                coins = profile?.coins ?: 50L,
                                onTapLetter = viewModel::tapAdventureLetter,
                                onBackspace = viewModel::backspaceAdventure,
                                onClear = viewModel::clearAdventureWord,
                                onShuffle = viewModel::shuffleAdventureRack,
                                onSubmit = viewModel::submitAdventureWord,
                                onUseHint = viewModel::useAdventureHint,
                                onNextLevel = { nextLevel ->
                                    viewModel.startAdventureLevel(nextLevel)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_BLITZ) {
                            BlitzGameScreen(
                                state = blitzState,
                                bestScore = profile?.blitzBestScore ?: 0L,
                                onStartRound = viewModel::startBlitzRound,
                                onTapLetter = viewModel::tapBlitzLetter,
                                onBackspace = viewModel::backspaceBlitz,
                                onSkip = viewModel::skipBlitzPuzzle,
                                onBack = {
                                    viewModel.resetBlitzToReady()
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable(ROUTE_KATLA) {
                            KatlaGameScreen(
                                state = katlaState,
                                onTapKey = viewModel::tapKatlaKey,
                                onBackspace = viewModel::backspaceKatla,
                                onSubmit = viewModel::submitKatlaGuess,
                                onToggleClue = viewModel::toggleKatlaClue,
                                onNewGame = viewModel::startNewKatlaGame,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
