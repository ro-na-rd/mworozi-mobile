package rw.mworozi.mobile

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.setContent
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.data.AndroidKeyValueStore
import rw.mworozi.mobile.data.OfflineFarmQueue
import rw.mworozi.mobile.data.OfflineRegistrationQueue
import rw.mworozi.mobile.net.MworoziHttpApi
import rw.mworozi.mobile.net.MworoziSessionCookie
import rw.mworozi.mobile.sync.SyncScheduler
import rw.mworozi.mobile.ui.ChangePasswordScreen
import rw.mworozi.mobile.ui.ChangePasswordViewModel
import rw.mworozi.mobile.net.MemberRecordsDto
import rw.mworozi.mobile.ui.AdminHome
import rw.mworozi.mobile.ui.AdminLoadViewModel
import rw.mworozi.mobile.ui.AdminRecordsScreen
import rw.mworozi.mobile.ui.AdminMemberScreen
import rw.mworozi.mobile.ui.AdminMemberViewModel
import rw.mworozi.mobile.ui.FarmScreen
import rw.mworozi.mobile.ui.FarmViewModel
import rw.mworozi.mobile.ui.FarmsScreen
import rw.mworozi.mobile.ui.FarmsViewModel
import rw.mworozi.mobile.ui.HomeScreen
import rw.mworozi.mobile.ui.LaunchSplashScreen
import rw.mworozi.mobile.ui.OnboardingScreen
import rw.mworozi.mobile.ui.RegistrationScreen
import rw.mworozi.mobile.ui.RegistrationViewModel
import rw.mworozi.mobile.ui.SignInScreen
import rw.mworozi.mobile.ui.SignInViewModel
import rw.mworozi.mobile.ui.SharedRegistrationApp
import rw.mworozi.mobile.ui.theme.MworoziTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // The system splash (white, with the coat of arms) until the first Compose frame.
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val container = (application as MworoziApp).container
        setContent {
            MworoziTheme {
                AppNavigation(container)
            }
        }
    }
}

@Composable
private fun AppNavigation(container: AppContainer) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Anything saved while offline is sent when the app opens with a connection.
    LaunchedEffect(Unit) { SyncScheduler.enqueue(context) }

    // The farm or business opened from My farms, for its dashboard.
    var openedFarm by remember { mutableStateOf<rw.mworozi.mobile.net.FarmDto?>(null) }

    NavHost(navController = navController, startDestination = "splash") {
        composable("splash") {
            LaunchSplashScreen(
                destination = { launchDestination(container) },
                onNext = { route ->
                    // Home stays at the bottom of the back stack, as before, so every "back to home" still works.
                    navController.navigate("home") { popUpTo("splash") { inclusive = true } }
                    if (route != "home") navController.navigate(route)
                },
            )
        }
        composable("onboarding") {
            OnboardingScreen(
                onDone = {
                    container.onboarding.markSeen()
                    navController.navigate("signin") { popUpTo("onboarding") { inclusive = true } }
                },
            )
        }
        composable("home") {
            val items by container.registrations.observe().collectAsStateWithLifecycle(initialValue = emptyList())
            HomeScreen(
                items = items,
                onNewRegistration = { navController.navigate("register") },
                onMyFarms = { navController.navigate("farms") },
                onReview = { navController.navigate("admin") },
                onSharedApp = { navController.navigate("shared") },
                onRetry = { id -> scope.launch { container.registrations.requeue(id) } },
            )
        }
        composable("register") {
            val viewModel: RegistrationViewModel = viewModel(factory = RegistrationViewModel.factory(container))
            RegistrationScreen(
                viewModel = viewModel,
                onFinished = {
                    navController.popBackStack("home", inclusive = false)
                },
            )
        }
        composable("shared") {
            val store = remember { AndroidKeyValueStore(context) }
            val session = remember { MworoziSessionCookie(store) }
            val api = remember {
                MworoziHttpApi(
                    baseUrl = BuildConfig.API_BASE_URL,
                    session = session,
                )
            }
            val registrations = remember { OfflineRegistrationQueue(store) }
            val farmQueue = remember { OfflineFarmQueue(store) }
            DisposableEffect(api) {
                onDispose { api.close() }
            }
            SharedRegistrationApp(
                api = api,
                registrations = registrations,
                farmQueue = farmQueue,
                store = store,
                onExit = { navController.popBackStack() },
            )
        }
        composable("signin") {
            val viewModel: SignInViewModel = viewModel(factory = SignInViewModel.factory(container))
            SignInScreen(
                viewModel = viewModel,
                // Administrators and associations land on the review list; farmers on their farms.
                onSignedIn = {
                    val next = when {
                        container.auth.mustChangePassword -> "change-password"
                        container.auth.isAdmin -> "admin"
                        else -> "farms"
                    }
                    navController.navigate(next) { popUpTo("signin") { inclusive = true } }
                },
                onBack = { navController.popBackStack() },
                onRegister = { navController.navigate("register") { popUpTo("signin") { inclusive = true } } },
            )
        }
        composable("farms") {
            val viewModel: FarmsViewModel = viewModel(factory = FarmsViewModel.factory(container))
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.needsSignIn) {
                if (state.needsSignIn) goToSignIn(navController)
            }
            // As the design: a farmer with one approved farm lands on its dashboard (the Pig app for pig farmers).
            // Only once, so Back from the dashboard comes to My farms (to sign out, or refresh).
            var autoOpened by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(state.farms) {
                val only = state.farms.singleOrNull()
                if (!autoOpened && only != null && only.approved) {
                    autoOpened = true
                    openedFarm = only
                    navController.navigate("board")
                }
            }
            FarmsScreen(
                viewModel = viewModel,
                // Every farm opens as the prototype's phone app for its kind (Broiler, Layer and Pig apps), or its
                // business dashboard (beekeepers, honey collectors and processors, hatcheries, feed mills…).
                onOpenFarm = { farm ->
                    openedFarm = farm
                    navController.navigate("board")
                },
                onSignOut = {
                    container.signOutAndForget()
                    navController.popBackStack("home", inclusive = false)
                },
                onBack = { navController.popBackStack("home", inclusive = false) },
            )
        }
        composable("change-password") {
            val viewModel: ChangePasswordViewModel = viewModel(factory = ChangePasswordViewModel.factory(container))
            ChangePasswordScreen(
                viewModel = viewModel,
                onDone = {
                    val next = if (container.auth.isAdmin) "admin" else "farms"
                    navController.navigate(next) { popUpTo("change-password") { inclusive = true } }
                },
                onBack = { navController.popBackStack() },
            )
        }
        composable("admin") {
            // An administrator with a one-time password chooses their own first.
            if (container.auth.mustChangePassword) {
                LaunchedEffect(Unit) {
                    navController.navigate("change-password") { popUpTo("admin") { inclusive = true } }
                }
            }
            AdminHome(
                container = container,
                onOpenMember = { reference -> navController.navigate("admin/$reference") },
                onNeedsSignIn = { navController.navigate("signin") { popUpTo("home") } },
                onSignOut = {
                    container.signOutAndForget()
                    navController.popBackStack("home", inclusive = false)
                },
            )
        }
        composable("admin/{reference}") { entry ->
            val reference = entry.arguments?.getString("reference").orEmpty()
            val viewModel: AdminMemberViewModel = viewModel(
                key = "admin-$reference",
                factory = AdminMemberViewModel.factory(container, reference),
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.needsSignIn) {
                if (state.needsSignIn) navController.navigate("signin") { popUpTo("home") }
            }
            AdminMemberScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onRecords = { navController.navigate("admin/$reference/records") },
            )
        }
        composable("admin/{reference}/records") { entry ->
            val reference = entry.arguments?.getString("reference").orEmpty()
            val viewModel: AdminLoadViewModel<MemberRecordsDto> = viewModel(
                key = "admin-records-$reference",
                factory = AdminLoadViewModel.factory(container) { it.loadRecords(reference) },
            )
            AdminRecordsScreen(
                viewModel = viewModel,
                title = reference,
                onNeedsSignIn = { navController.navigate("signin") { popUpTo("home") } },
                onBack = { navController.popBackStack() },
            )
        }
        composable("board") {
            val farm = openedFarm
            if (farm == null) {
                LaunchedEffect(Unit) { navController.popBackStack() }
            } else {
                // Inside the phone's safe area, as on iOS: the header below the status bar, the tabs above the
                // gesture bar. The greeting carries the farmer's name, as the design ("Hello, Claudine").
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier
                        .fillMaxSize()
                        .background(androidx.compose.ui.graphics.Color.White)
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    rw.mworozi.mobile.ui.FarmerDashboardScreen(
                        api = container.sharedApi,
                        store = container.sharedStore,
                        json = container.json,
                        farm = farm,
                        firstName = container.auth.firstName,
                        onBack = { navController.popBackStack() },
                        onSessionEnded = { goToSignIn(navController) },
                    )
                }
            }
        }
        composable("farm/{farmId}") { entry ->
            val farmId = entry.arguments?.getString("farmId").orEmpty()
            val viewModel: FarmViewModel = viewModel(
                key = "farm-$farmId",
                factory = FarmViewModel.factory(container, farmId),
            )
            val state by viewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.needsSignIn) {
                if (state.needsSignIn) goToSignIn(navController)
            }
            FarmScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
    }
}

/**
 * Where the app opens, from saved state only: the welcome walkthrough once, then sign-in when nobody is signed in.
 * A signed-in person goes to their dashboard: administrators to the admin screens, farmers to their farms (and on to their farm's dashboard).
 */
// After the splash page: the sign-in page, or the person's own screens when this phone is already signed in.
private fun launchDestination(container: AppContainer): String = when {
    !container.auth.isSignedIn -> "signin"
    container.auth.mustChangePassword -> "change-password"
    container.auth.isAdmin -> "admin"
    // A farmer goes to their farms, and from there straight to their farm's dashboard (as the design).
    else -> "farms"
}

private fun goToSignIn(navController: NavController) {
    navController.navigate("signin") { popUpTo("farms") { inclusive = true } }
}
