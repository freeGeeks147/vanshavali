package com.vanshavali.app.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vanshavali.app.ui.screens.BackupScreen
import com.vanshavali.app.ui.screens.EditPersonScreen
import com.vanshavali.app.ui.screens.FamilyScreen
import com.vanshavali.app.ui.screens.JoinScreen
import com.vanshavali.app.ui.screens.QrScreen
import com.vanshavali.app.ui.screens.SharingScreen
import com.vanshavali.app.ui.screens.TreeMode
import com.vanshavali.app.ui.screens.TreeScreen
import com.vanshavali.app.ui.screens.UpcomingScreen
import kotlinx.coroutines.flow.MutableStateFlow

object Routes {
    const val HOME = "home"
    const val EDIT = "edit/{id}"
    const val TREE = "tree/{id}?mode={mode}"
    const val QR = "qr/{id}"
    const val JOIN = "join"
    const val BACKUP = "backup"
    const val MEMBERS = "members"
    const val UPCOMING = "upcoming"

    fun edit(id: Long) = "edit/$id"
    fun tree(id: Long, mode: TreeMode = TreeMode.DESCENDANTS) = "tree/$id?mode=${mode.name}"
    fun qr(id: Long) = "qr/$id"
}

@Composable
fun AppNavigation(openedLink: MutableStateFlow<String?> = MutableStateFlow(null)) {
    val nav = rememberNavController()
    val vm: FamilyViewModel = viewModel()
    val snackbar = remember { SnackbarHostState() }
    // A link the app was opened with waits here until the join screen takes it.
    val pendingLink = remember { MutableStateFlow<String?>(null) }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(openedLink) {
        openedLink.collect { link ->
            if (link != null) {
                pendingLink.value = link
                openedLink.value = null
                nav.navigate(Routes.JOIN) { launchSingleTop = true }
            }
        }
    }

    val longArg = { name: String -> navArgument(name) { type = NavType.LongType; defaultValue = -1L } }
    val stringArg = { name: String, default: String -> navArgument(name) { type = NavType.StringType; defaultValue = default } }
    val home = { nav.popBackStack(Routes.HOME, inclusive = false) }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            FamilyScreen(
                vm = vm,
                snackbar = snackbar,
                onEdit = { nav.navigate(Routes.edit(it)) },
                onTree = { nav.navigate(Routes.tree(it)) },
                onQr = { nav.navigate(Routes.qr(it)) },
                onScan = { nav.navigate(Routes.JOIN) },
                onUpcoming = { nav.navigate(Routes.UPCOMING) },
                onBackup = { nav.navigate(Routes.BACKUP) },
                onMembers = { nav.navigate(Routes.MEMBERS) },
            )
        }
        composable(Routes.EDIT, arguments = listOf(longArg("id"))) { entry ->
            EditPersonScreen(vm = vm, snackbar = snackbar, personId = entry.arguments!!.getLong("id"), onDone = { nav.popBackStack() })
        }
        composable(Routes.TREE, arguments = listOf(longArg("id"), stringArg("mode", TreeMode.DESCENDANTS.name))) { entry ->
            val args = entry.arguments!!
            TreeScreen(
                vm = vm,
                personId = args.getLong("id"),
                initialMode = TreeMode.valueOf(args.getString("mode") ?: TreeMode.DESCENDANTS.name),
                onBack = { nav.popBackStack() },
                // Tapping someone in the big tree shows their family on the home screen.
                onOpenPerson = { vm.open(it); home() },
            )
        }
        composable(Routes.QR, arguments = listOf(longArg("id"))) { entry ->
            QrScreen(
                vm = vm,
                personId = entry.arguments!!.getLong("id"),
                onBack = { nav.popBackStack() },
                onScan = { nav.navigate(Routes.JOIN) },
                onMembers = { nav.navigate(Routes.MEMBERS) },
            )
        }
        composable(Routes.JOIN) {
            val link = remember { pendingLink.value.also { pendingLink.value = null } }
            JoinScreen(
                vm = vm,
                snackbar = snackbar,
                link = link,
                onDone = { vm.goToMe(); home() },
                onBack = { nav.popBackStack() },
                onMembers = { nav.navigate(Routes.MEMBERS) },
            )
        }
        composable(Routes.BACKUP) {
            BackupScreen(vm = vm, snackbar = snackbar, onBack = { nav.popBackStack() })
        }
        composable(Routes.UPCOMING) {
            UpcomingScreen(vm = vm, onBack = { nav.popBackStack() }, onOpenPerson = { vm.open(it); home() })
        }
        composable(Routes.MEMBERS) {
            SharingScreen(snackbar = snackbar, onBack = { nav.popBackStack() })
        }
    }
}
