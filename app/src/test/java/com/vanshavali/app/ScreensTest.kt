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
import com.vanshavali.app.ui.QrState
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
                            person = p, state = QrState.Ready("https://vanshavali-3dc0a.web.app/?join=ABCD2345&p=${p.id}", "ABCD2345"),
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
}
