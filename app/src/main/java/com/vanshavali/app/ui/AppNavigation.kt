package com.vanshavali.app.ui

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vanshavali.app.R
import com.vanshavali.app.ui.screens.CommentsScreen
import com.vanshavali.app.ui.screens.ComposePostScreen
import com.vanshavali.app.ui.screens.FeedScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vanshavali.app.ui.screens.AddShagunScreen
import com.vanshavali.app.ui.screens.BackupScreen
import com.vanshavali.app.ui.screens.CareScreen
import com.vanshavali.app.ui.screens.RishtaDetailScreen
import com.vanshavali.app.ui.screens.RishtaEditScreen
import com.vanshavali.app.ui.screens.RishtaListScreen
import com.vanshavali.app.ui.screens.ShagunScreen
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
    const val COMPOSE = "compose"
    const val COMMENTS = "comments/{id}"
    const val CARE = "care/{id}"
    const val SHAGUN_ADD = "shagun/add"
    const val RISHTA_LIST = "rishta"
    const val RISHTA = "rishta/{id}"
    const val RISHTA_EDIT = "rishta/{id}/edit"

    fun edit(id: Long) = "edit/$id"
    fun tree(id: Long, mode: TreeMode = TreeMode.DESCENDANTS) = "tree/$id?mode=${mode.name}"
    fun qr(id: Long) = "qr/$id"
    fun comments(postId: String) = "comments/$postId"
    fun care(id: Long) = "care/$id"
    fun rishta(id: Long) = "rishta/$id"
    fun rishtaEdit(id: Long) = "rishta/$id/edit"
}

/** The pages at the bottom of the home screen. */
enum class HomeTab { FAMILY, NEWS, SHAGUN }

@Composable
fun AppNavigation(openedLink: MutableStateFlow<String?> = MutableStateFlow(null)) {
    val nav = rememberNavController()
    val vm: FamilyViewModel = viewModel()
    val feedVm: FeedViewModel = viewModel()
    val careVm: CareViewModel = viewModel()
    val shagunVm: ShagunViewModel = viewModel()
    val rishtaVm: RishtaViewModel = viewModel()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(HomeTab.FAMILY) }
    val unread by feedVm.unread.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    val graph by vm.graph.collectAsStateWithLifecycle()
    val bottomBar: @Composable () -> Unit = {
        NavigationBar {
            NavigationBarItem(
                selected = tab == HomeTab.FAMILY,
                onClick = { tab = HomeTab.FAMILY },
                icon = {
                    BadgedBox(badge = { if (requests.isNotEmpty()) Badge { Text("${requests.size}") } }) {
                        Icon(painterResource(R.drawable.ic_tree), null)
                    }
                },
                label = { Text(stringResource(R.string.tab_family)) },
            )
            NavigationBarItem(
                selected = tab == HomeTab.NEWS,
                onClick = { tab = HomeTab.NEWS },
                icon = {
                    BadgedBox(badge = { if (unread > 0 && tab != HomeTab.NEWS) Badge { Text(if (unread > 99) "99+" else "$unread") } }) {
                        Icon(painterResource(R.drawable.ic_news), null)
                    }
                },
                label = { Text(stringResource(R.string.tab_news)) },
            )
            NavigationBarItem(
                selected = tab == HomeTab.SHAGUN,
                onClick = { tab = HomeTab.SHAGUN },
                icon = { Icon(painterResource(R.drawable.ic_gift), null) },
                label = { Text(stringResource(R.string.tab_shagun)) },
            )
        }
    }
    // A link the app was opened with waits here until the join screen takes it.
    val pendingLink = remember { MutableStateFlow<String?>(null) }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(careVm) {
        careVm.messages.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(rishtaVm) {
        rishtaVm.messages.collect { snackbar.showSnackbar(it) }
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
            // A new user (empty tree) always sees the welcome on the family page.
            if (tab == HomeTab.NEWS && graph?.isEmpty() == false) {
                FeedScreen(
                    vm = vm,
                    feedVm = feedVm,
                    snackbar = snackbar,
                    bottomBar = bottomBar,
                    onCompose = { nav.navigate(Routes.COMPOSE) },
                    onComments = { nav.navigate(Routes.comments(it)) },
                    onOpenPerson = { vm.open(it); tab = HomeTab.FAMILY },
                    onShowQr = { vm.me.value?.let { nav.navigate(Routes.qr(it)) } ?: run { tab = HomeTab.FAMILY } },
                )
                return@composable
            }
            if (tab == HomeTab.SHAGUN && graph?.isEmpty() == false) {
                ShagunScreen(shagunVm = shagunVm, snackbar = snackbar, bottomBar = bottomBar, onAdd = { nav.navigate(Routes.SHAGUN_ADD) })
                return@composable
            }
            FamilyScreen(
                bottomBar = bottomBar,
                vm = vm,
                snackbar = snackbar,
                onEdit = { nav.navigate(Routes.edit(it)) },
                onTree = { nav.navigate(Routes.tree(it)) },
                onQr = { nav.navigate(Routes.qr(it)) },
                onScan = { nav.navigate(Routes.JOIN) },
                onUpcoming = { nav.navigate(Routes.UPCOMING) },
                onBackup = { nav.navigate(Routes.BACKUP) },
                onMembers = { nav.navigate(Routes.MEMBERS) },
                careVm = careVm,
                rishtaVm = rishtaVm,
                onCare = { nav.navigate(Routes.care(it)) },
                onRishta = { id, started -> nav.navigate(if (started) Routes.rishta(id) else Routes.rishtaEdit(id)) },
                onRishtaList = { nav.navigate(Routes.RISHTA_LIST) },
            )
        }
        composable(Routes.CARE, arguments = listOf(longArg("id"))) { entry ->
            CareScreen(
                vm = vm, careVm = careVm, snackbar = snackbar, personId = entry.arguments!!.getLong("id"),
                onBack = { nav.popBackStack() },
                onQr = { nav.navigate(Routes.qr(it)) },
            )
        }
        composable(Routes.SHAGUN_ADD) {
            AddShagunScreen(vm = vm, shagunVm = shagunVm, onBack = { nav.popBackStack() })
        }
        composable(Routes.RISHTA_LIST) {
            RishtaListScreen(vm = vm, rishtaVm = rishtaVm, onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.rishta(it)) })
        }
        composable(Routes.RISHTA, arguments = listOf(longArg("id"))) { entry ->
            val id = entry.arguments!!.getLong("id")
            RishtaDetailScreen(
                vm = vm, rishtaVm = rishtaVm, snackbar = snackbar, personId = id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Routes.rishtaEdit(id)) },
            )
        }
        composable(Routes.RISHTA_EDIT, arguments = listOf(longArg("id"))) { entry ->
            val id = entry.arguments!!.getLong("id")
            RishtaEditScreen(
                vm = vm, rishtaVm = rishtaVm, personId = id,
                onBack = { nav.popBackStack() },
                // A new biodata goes on to show itself; a changed one goes back to it.
                onSaved = {
                    nav.popBackStack()
                    if (nav.currentBackStackEntry?.destination?.route != Routes.RISHTA) nav.navigate(Routes.rishta(id))
                },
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
        composable(Routes.COMPOSE) {
            ComposePostScreen(vm = vm, feedVm = feedVm, onBack = { nav.popBackStack() })
        }
        composable(Routes.COMMENTS, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            CommentsScreen(
                vm = vm, feedVm = feedVm, postId = entry.arguments?.getString("id").orEmpty(),
                onBack = { nav.popBackStack() },
                onOpenPerson = { vm.open(it); tab = HomeTab.FAMILY; home() },
            )
        }
        composable(Routes.MEMBERS) {
            SharingScreen(snackbar = snackbar, onBack = { nav.popBackStack() })
        }
    }
}
