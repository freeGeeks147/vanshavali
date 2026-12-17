package com.vanshavali.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.performScrollTo
import com.vanshavali.app.cloud.JoinRequest
import com.vanshavali.app.feed.ExampleFeed
import com.vanshavali.app.ui.QrState
import com.vanshavali.app.ui.components.JoinRequestCard
import com.vanshavali.app.ui.components.WaitingCard
import com.vanshavali.app.ui.screens.CommentsContent
import com.vanshavali.app.ui.screens.ComposeContent
import com.vanshavali.app.ui.screens.FeedContent
import com.vanshavali.app.ui.screens.RequestSentContent
import kotlinx.coroutines.runBlocking
import com.vanshavali.app.ui.components.AddRelativeForm
import com.vanshavali.app.ui.screens.ChooseRelationContent
import com.vanshavali.app.ui.screens.FamilyNavigator
import com.vanshavali.app.ui.screens.PersonDetails
import com.vanshavali.app.ui.screens.PersonForm
import com.vanshavali.app.ui.screens.QrContent
import com.vanshavali.app.ui.screens.WelcomeContent
import com.vanshavali.app.ui.theme.VanshavaliTheme
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.graph.closeFamily
import com.vanshavali.core.kinship.RelationshipFinder
import com.vanshavali.core.model.Gender
import com.vanshavali.core.model.Person
import com.vanshavali.core.sample.ExampleFamilies
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Opens the app's screens with the example of 10 families, taps through them like a user and
 * saves a picture of every step to build/screenshots (published by CI for review).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h1250dp-xhdpi")
class ScreensTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val g = ExampleFamilies.graph
    private val finder = RelationshipFinder(g)
    private val relations = g.people.filter { it.id != ExampleFamilies.ME }
        .mapNotNull { p -> finder.find(ExampleFamilies.ME, p.id)?.let { p.id to it } }.toMap()

    private fun snap(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Who is in the middle; tapping a card changes it, and so can the test. */
    private val center = mutableLongStateOf(ExampleFamilies.ME)

    /** The home screen's body, with the person in the middle kept in [center]. */
    private fun showFamily(start: Long, graph: FamilyGraph = g, canEdit: Boolean = true) {
        center.longValue = start
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var shown by this@ScreensTest.center
                    val close = graph.closeFamily(shown)!!
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(12.dp))
                        FamilyNavigator(
                            close = close, meId = ExampleFamilies.ME, relations = relations, canEdit = canEdit,
                            onOpen = { shown = it }, onAdd = {},
                        )
                        Spacer(Modifier.height(16.dp))
                        PersonDetails(
                            person = close.person, isMe = shown == ExampleFamilies.ME, relation = relations[shown],
                            canEdit = canEdit, onEdit = {}, onQr = {}, onTree = {},
                        )
                    }
                }
            }
        }
    }

    @Test
    fun welcome() {
        compose.setContent {
            VanshavaliTheme { Surface(Modifier.fillMaxSize()) { WelcomeContent(onStart = { _, _, _ -> }, onScan = {}, onExample = {}, onRestore = {}) } }
        }
        snap("01-welcome")
        compose.onNodeWithText("Name").performTextInput("Amit")
        compose.onNodeWithText("Male").performClick()
        snap("02-welcome-filled")
    }

    @Test
    fun tapThroughTheFamilies() {
        showFamily(ExampleFamilies.ME)
        snap("03-me-amit")
        compose.onNodeWithText("Children of Amit").assertIsDisplayed()

        // Father, then his mother (from the Verma family), then her brother's family.
        compose.onNodeWithContentDescription("Suresh Sharma").performClick()
        compose.waitForIdle()
        assertEquals(ExampleFamilies.SURESH, center.longValue)
        snap("04-father-suresh")

        compose.onNodeWithContentDescription("Kamla Sharma").performClick()
        compose.waitForIdle()
        assertEquals(ExampleFamilies.KAMLA, center.longValue)
        snap("05-dadi-kamla")

        compose.onNodeWithContentDescription("Rajesh Verma").performClick()
        compose.waitForIdle()
        snap("06-rajesh-verma")

        // Over to my wife's family.
        center.longValue = ExampleFamilies.PRIYA
        snap("07-wife-priya")
        compose.onNodeWithContentDescription("Gopal Tiwari").performClick()
        compose.waitForIdle()
        snap("08-sasur-gopal")
    }

    @Test
    fun everyoneInTheTenFamiliesOpens() {
        showFamily(ExampleFamilies.ME)
        for (p in g.people) {
            center.longValue = p.id
            compose.waitForIdle()
            // Their full name is shown in the details under the family.
            assertTrue(p.displayName, compose.onAllNodesWithText(p.displayName).fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test
    fun viewerSeesNoPlusCards() {
        showFamily(ExampleFamilies.AARAV, canEdit = false)
        snap("09-viewer-aarav")
    }

    @Test
    fun aNewFamily() {
        val me = Person(1, "Amit", "Sharma", Gender.MALE)
        showFamily(1, graph = FamilyGraph(listOf(me), emptyList()))
        snap("10-new-family-just-me")
    }

    @Test
    fun addForms() {
        val me = Person(1, "Amit", "Sharma", Gender.MALE)
        val graph = FamilyGraph(listOf(me), emptyList())
        val kind = mutableStateOf(RelationKind.FATHER)
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize()) { key(kind.value) { AddRelativeForm(graph, me, kind.value, {}, { _, _ -> }, {}) } }
            }
        }
        snap("11-add-father")
        kind.value = RelationKind.SON
        snap("12-add-child-ask")
        compose.onNodeWithText("Daughter").performClick()
        snap("13-add-daughter")
    }

    @Test
    fun editForm() {
        val p = g[ExampleFamilies.SURESH]!!
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize()) { PersonForm(Modifier, g, p, isMe = false, onSave = {}, onDelete = {}, onMerge = {}, onUnlink = {}, onThisIsMe = {}) }
            }
        }
        snap("14-edit-suresh")
    }

    @Test
    fun qrAndJoin() {
        val p = g[ExampleFamilies.SURESH]!!
        val step = mutableStateOf(0)
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (step.value == 0) {
                        QrContent(
                            person = p,
                            state = QrState.Ready(
                                link = "https://vanshavali-3dc0a.web.app/?f=AbCdEfGhIjKlMnOp&p=${p.id}&g=m&n=Suresh%20Sharma&c=ABCD2345",
                                shareLink = "https://vanshavali-3dc0a.web.app/?f=AbCdEfGhIjKlMnOp&p=${p.id}&g=m&n=Suresh%20Sharma",
                                expiresAt = System.currentTimeMillis() + 600_000L,
                            ),
                            minutesLeft = 10,
                            onShare = {}, onScan = {}, onRetry = {}, onMembers = {},
                        )
                    } else {
                        ChooseRelationContent(qrPerson = p, familyName = "Sharma Parivar", needMyName = true, onChoose = { _, _, _, _ -> }, onJustLook = {})
                    }
                }
            }
        }
        snap("15-qr-suresh")
        step.value = 1
        snap("16-who-is-suresh")
        compose.onNodeWithText("My father").performClick()
        snap("17-who-is-suresh-father")
    }

    /** Someone far away opens a WhatsApp invite: they can only ask, and wait to be accepted. */
    @Test
    fun askToJoin() {
        // From the link they know only the name: they see nothing else of the family.
        val suresh = Person(id = ExampleFamilies.SURESH, givenName = "Suresh", surname = "Sharma", gender = Gender.MALE)
        val sent = mutableStateOf(false)
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (!sent.value) {
                        ChooseRelationContent(
                            qrPerson = suresh, familyName = "", needMyName = true, asking = true,
                            onChoose = { _, _, _, _ -> sent.value = true }, onJustLook = {},
                        )
                    } else {
                        RequestSentContent(personName = "Suresh Sharma", onOk = {})
                    }
                }
            }
        }
        compose.onNodeWithText("My brother").performClick()
        compose.onNodeWithText("Name").performTextInput("Ramesh")
        compose.onNodeWithText("Male").performClick()
        snap("18-ask-to-join")
        assertTrue(compose.onAllNodesWithText("Another relative: just open the family").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Ask to join").performClick()
        compose.onNodeWithText("Request sent").assertIsDisplayed()
        snap("19-request-sent")
    }

    /** The family sees who is asking, and what they say they are, and accepts or declines. */
    @Test
    fun joinRequests() {
        val answered = mutableListOf<String>()
        val requests = listOf(
            JoinRequest("u1", "Rohan", "Gupta", Gender.MALE, RelationKind.SISTER, ExampleFamilies.RIYA, "Riya Gupta"),
            JoinRequest("u2", "Kiran", "Sharma", Gender.FEMALE, RelationKind.SPOUSE, ExampleFamilies.ROHIT, "Rohit Sharma"),
            JoinRequest("u3", "Suresh", "Sharma", Gender.MALE, null, ExampleFamilies.SURESH, "Suresh Sharma"),
        )
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        requests.forEach { r -> JoinRequestCard(r, onAccept = { answered += "yes ${r.name}" }, onDecline = { answered += "no ${r.name}" }) }
                        WaitingCard(onCancel = {})
                    }
                }
            }
        }
        compose.onNodeWithText("Brother of Riya Gupta").assertIsDisplayed()
        compose.onNodeWithText("Wife of Rohit Sharma").assertIsDisplayed()
        compose.onNodeWithText("Says they are Suresh Sharma").assertIsDisplayed()
        snap("20-join-requests")
        compose.onAllNodesWithText("Accept")[0].performClick()
        compose.onAllNodesWithText("Decline")[1].performClick()
        assertEquals(listOf("yes Rohan", "no Kiran"), answered)
    }

    /** The example family's news: wishes, photos of good news, who joined, reactions, comments. */
    @Test
    fun familyNews() {
        val store = ExampleFeed.create(compose.activity)
        val screen = mutableStateOf("feed")
        compose.setContent {
            VanshavaliTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val posts by store.posts.collectAsState(null)
                    when (screen.value) {
                        "feed" -> FeedContent(
                            posts = posts, available = true, graph = g, relations = relations, myUid = store.myUid,
                            photoOf = { null }, onCompose = { screen.value = "compose" },
                            onReact = { post, emoji -> runBlocking { store.react(post.id, if (post.reactions[store.myUid] == emoji) null else emoji) } },
                            onComments = { screen.value = it.id },
                            onWish = { post -> runBlocking { store.react(post.id, "🎉"); store.comment(post.id, "Amit Sharma", "Happy birthday Dadi! 🎂") } },
                            onWhatsApp = { _, _ -> }, onOpenPerson = {}, onDelete = {}, onShowQr = {},
                        )
                        "compose" -> ComposeContent(
                            text = "Rohit got into IIT! 🎉", onText = {}, photo = null, hasPhoto = false, posting = false,
                            onPickPhoto = {}, onRemovePhoto = {}, onPost = {},
                        )
                        "none" -> FeedContent(
                            posts = emptyList(), available = false, graph = g, relations = relations, myUid = "", photoOf = { null },
                            onCompose = {}, onReact = { _, _ -> }, onComments = {}, onWish = {}, onWhatsApp = { _, _ -> },
                            onOpenPerson = {}, onDelete = {}, onShowQr = {},
                        )
                        else -> {
                            val post = posts?.firstOrNull { it.id == screen.value }
                            val comments by store.comments(screen.value).collectAsState(emptyList())
                            if (post != null) CommentsContent(
                                post = post, comments = comments, graph = g, relations = relations, myUid = store.myUid,
                                photoOf = { null }, onReact = {}, onWish = {}, onWhatsApp = {}, onOpenPerson = {},
                                onDeletePost = {}, onSend = { text -> runBlocking { store.comment(post.id, "Amit Sharma", text) } },
                                onDeleteComment = {},
                            )
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Happy birthday, Kamla Sharma!").assertIsDisplayed()
        snap("30-news")
        // One tap wishes Dadi: the button changes and the wish is added.
        compose.onNodeWithText("🎂 Wish happy birthday").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Wished ✓").assertIsDisplayed()
        compose.onNodeWithText("4 comments").assertIsDisplayed()
        snap("31-news-wished")
        // A heart on Aarav's first steps.
        compose.onNodeWithText("Aarav took his first steps today! 👣").performScrollTo()
        snap("32-news-more")
        compose.onNodeWithText("4 comments").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Happy birthday Dadi! 🎂").assertIsDisplayed()
        compose.onNodeWithText("Write a comment…").performTextInput("Bahut badhai 🙏")
        compose.onNodeWithContentDescription("Send").performClick()
        compose.waitForIdle()
        snap("33-news-comments")
        screen.value = "compose"
        snap("34-news-write")
        screen.value = "none"
        snap("35-news-not-shared")
    }
}
