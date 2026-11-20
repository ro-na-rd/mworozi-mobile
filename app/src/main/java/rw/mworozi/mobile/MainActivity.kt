package rw.mworozi.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import rw.mworozi.mobile.di.AppContainer
import rw.mworozi.mobile.sync.SyncScheduler
import rw.mworozi.mobile.ui.HomeScreen
import rw.mworozi.mobile.ui.RegistrationScreen
import rw.mworozi.mobile.ui.RegistrationViewModel
import rw.mworozi.mobile.ui.theme.MworoziTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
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

    // Anything saved while offline is sent when the app opens with a connection.
    LaunchedEffect(Unit) { SyncScheduler.enqueue(context) }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            val items by container.registrations.observe().collectAsStateWithLifecycle(initialValue = emptyList())
            HomeScreen(
                items = items,
                onNewRegistration = { navController.navigate("register") },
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
    }
}
