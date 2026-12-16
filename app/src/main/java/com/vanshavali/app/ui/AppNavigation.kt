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
import com.vanshavali.app.ui.screens.GotraScreen
import com.vanshavali.app.ui.screens.HomeScreen
import com.vanshavali.app.ui.screens.PersonDetailScreen
import com.vanshavali.app.ui.screens.RelationshipScreen
import com.vanshavali.app.ui.screens.SharingScreen
import com.vanshavali.app.ui.screens.TreeMode
import com.vanshavali.app.ui.screens.TreeScreen
import com.vanshavali.app.ui.screens.UpcomingScreen
import com.vanshavali.core.graph.RelationKind

object Routes {
    const val HOME = "home"
    const val PERSON = "person/{id}"
    const val EDIT = "edit?id={id}&of={of}&rel={rel}"
    const val TREE = "tree/{id}?mode={mode}"
    const val RELATION = "relation?a={a}&b={b}"
    const val GOTRA = "gotra?a={a}"
    const val BACKUP = "backup"
    const val SHARING = "sharing"
    const val UPCOMING = "upcoming"

    fun person(id: Long) = "person/$id"
    fun edit(id: Long? = null, of: Long? = null, rel: RelationKind? = null) =
        "edit?id=${id ?: -1}&of=${of ?: -1}&rel=${rel?.name ?: ""}"
    fun tree(id: Long, mode: TreeMode = TreeMode.DESCENDANTS) = "tree/$id?mode=${mode.name}"
    fun relation(a: Long? = null, b: Long? = null) = "relation?a=${a ?: -1}&b=${b ?: -1}"
    fun gotra(a: Long? = null) = "gotra?a=${a ?: -1}"
}

private fun Long.orNull(): Long? = takeIf { it >= 0 }

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    val vm: FamilyViewModel = viewModel()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    val longArg = { name: String -> navArgument(name) { type = NavType.LongType; defaultValue = -1L } }
    val stringArg = { name: String, default: String -> navArgument(name) { type = NavType.StringType; defaultValue = default } }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                vm = vm,
                snackbar = snackbar,
                onOpenPerson = { nav.navigate(Routes.person(it)) },
                onAddPerson = { nav.navigate(Routes.edit()) },
                onEditPerson = { nav.navigate(Routes.edit(id = it)) },
                onAddRelative = { id, kind -> nav.navigate(Routes.edit(of = id, rel = kind)) },
                onUpcoming = { nav.navigate(Routes.UPCOMING) },
                onRelationship = { nav.navigate(Routes.relation()) },
                onGotra = { nav.navigate(Routes.gotra()) },
                onBackup = { nav.navigate(Routes.BACKUP) },
                onSharing = { nav.navigate(Routes.SHARING) },
            )
        }
        composable(Routes.PERSON, arguments = listOf(longArg("id"))) { entry ->
            val id = entry.arguments!!.getLong("id")
            PersonDetailScreen(
                vm = vm,
                snackbar = snackbar,
                personId = id,
                onBack = { nav.popBackStack() },
                onOpenPerson = { nav.navigate(Routes.person(it)) },
                onEdit = { nav.navigate(Routes.edit(id = id)) },
                onAddRelative = { kind -> nav.navigate(Routes.edit(of = id, rel = kind)) },
                onTree = { mode -> nav.navigate(Routes.tree(id, mode)) },
                onRelationship = { nav.navigate(Routes.relation(a = id)) },
                onGotra = { nav.navigate(Routes.gotra(a = id)) },
                onSharing = { nav.navigate(Routes.SHARING) },
            )
        }
        composable(Routes.EDIT, arguments = listOf(longArg("id"), longArg("of"), stringArg("rel", ""))) { entry ->
            val args = entry.arguments!!
            val rel = args.getString("rel").orEmpty().takeIf { it.isNotEmpty() }?.let { RelationKind.valueOf(it) }
            EditPersonScreen(
                vm = vm,
                snackbar = snackbar,
                personId = args.getLong("id").orNull(),
                ofId = args.getLong("of").orNull(),
                relation = rel,
                onDone = { savedId ->
                    nav.popBackStack()
                    // A brand-new person with no relative context: open their page next.
                    if (args.getLong("id") < 0 && args.getLong("of") < 0) nav.navigate(Routes.person(savedId))
                },
                onCancel = { nav.popBackStack() },
            )
        }
        composable(Routes.TREE, arguments = listOf(longArg("id"), stringArg("mode", TreeMode.DESCENDANTS.name))) { entry ->
            val args = entry.arguments!!
            TreeScreen(
                vm = vm,
                personId = args.getLong("id"),
                initialMode = TreeMode.valueOf(args.getString("mode") ?: TreeMode.DESCENDANTS.name),
                onBack = { nav.popBackStack() },
                onOpenPerson = { nav.navigate(Routes.person(it)) },
            )
        }
        composable(Routes.RELATION, arguments = listOf(longArg("a"), longArg("b"))) { entry ->
            val args = entry.arguments!!
            RelationshipScreen(
                vm = vm,
                initialA = args.getLong("a").orNull(),
                initialB = args.getLong("b").orNull(),
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.GOTRA, arguments = listOf(longArg("a"))) { entry ->
            GotraScreen(vm = vm, initialA = entry.arguments!!.getLong("a").orNull(), onBack = { nav.popBackStack() })
        }
        composable(Routes.BACKUP) {
            BackupScreen(vm = vm, snackbar = snackbar, onBack = { nav.popBackStack() })
        }
        composable(Routes.UPCOMING) {
            UpcomingScreen(vm = vm, onBack = { nav.popBackStack() }, onOpenPerson = { nav.navigate(Routes.person(it)) })
        }
        composable(Routes.SHARING) {
            SharingScreen(snackbar = snackbar, onBack = { nav.popBackStack() })
        }
    }
}
