package com.vanshavali.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The app without the cloud or background work, so tests never touch real servers. */
class OfflineTestApp : VanshavaliApp() {
    override val useCloud: Boolean = false
    override fun startBackgroundWork() {}

    override fun onCreate() {
        // Android keeps one view-model factory, holding the first test's app, in a static field.
        // Clear it so each test's screens talk to that test's own app.
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        (factory.declaredFields.asSequence() + factory.declaredClasses.flatMap { it.declaredFields.asList() })
            .filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }
            .forEach { it.isAccessible = true; it.set(null, null) }
        super.onCreate()
    }
}

/**
 * The whole app as a new user meets it: start a family, add relatives, move around, look at the
 * example of 10 families and its QR code. Saves pictures to build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = OfflineTestApp::class, qualifiers = "w411dp-h891dp-xhdpi")
class AppFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun snap(name: String) {
        compose.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(text: String) {
        try {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            // Show what was on screen instead.
            snap("fail-" + text.filter { it.isLetterOrDigit() }.take(30))
            println(compose.onRoot(useUnmergedTree = true).printToString())
            throw e
        }
    }

    private fun addRelative(card: String, name: String, choice: String? = null) {
        compose.onNodeWithText(card).performScrollTo().performClick()
        compose.waitForIdle()
        if (choice != null) compose.onNodeWithText(choice).performClick()
        compose.onNodeWithText("Name").performTextInput(name)
        compose.onNodeWithText("Add").performClick()
        waitFor(name)
    }

    @Test
    fun newUserBuildsAFamily() {
        waitFor("Start my family tree")
        snap("20-app-first-start")

        compose.onNodeWithText("Name").performTextInput("Ravi")
        compose.onNodeWithText("Surname").performTextInput("Kumar")
        compose.onNodeWithText("Male").performClick()
        compose.onNodeWithText("Start my family tree").performClick()
        waitFor("Parents of Ravi")
        snap("21-app-just-me")

        addRelative("Father", "Mohan")
        addRelative("Mother", "Sita")
        addRelative("Wife", "Pooja")
        addRelative("Son / Daughter", "Anya", choice = "Daughter")
        addRelative("Brother / Sister", "Vikram", choice = "Brother")
        snap("22-app-five-added")
        // Relations are worked out for the user: Mohan is Pita, Anya is Beti.
        compose.onNodeWithText("Pita").assertExists()
        compose.onNodeWithText("Beti").assertExists()

        // Tap the father: his family is shown; his children are Ravi and Vikram.
        compose.onNodeWithContentDescription("Mohan Kumar").performScrollTo().performClick()
        waitFor("Children of Mohan")
        assertTrue(compose.onAllNodesWithText("Vikram").fetchSemanticsNodes().isNotEmpty())
        snap("23-app-father")

        compose.onNodeWithText("Back to me").performClick()
        waitFor("Parents of Ravi")
    }

    @Test
    fun exampleFamilyAndQr() {
        waitFor("See an example family")
        compose.onNodeWithText("See an example family").performClick()
        waitFor("Example: 10 families")
        // Someone asks to join the example family: their request is on the home screen.
        waitFor("Rohan Gupta wants to join")
        snap("24-app-example-home")
        compose.onNodeWithText("Accept").performScrollTo().performClick()
        val accepted = "In a real family, Rohan Gupta would now see the family and join the tree."
        waitFor(accepted)
        // Let the message go, so it doesn't cover buttons near the bottom.
        compose.waitUntil(15_000) { compose.onAllNodesWithText(accepted).fetchSemanticsNodes().isEmpty() }

        // The family's news, with today's birthday and a one-tap wish.
        compose.onNodeWithText("News").performClick()
        waitFor("Happy birthday, Kamla Sharma!")
        snap("28-app-news")
        compose.onNodeWithText("3 comments").performClick()
        waitFor("Write a comment…")
        compose.onNodeWithText("Write a comment…").performTextInput("Jai Shri Krishna Dadi 🙏")
        compose.onNodeWithContentDescription("Send").performClick()
        waitFor("Jai Shri Krishna Dadi 🙏")
        snap("29-app-comments")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("4 comments")
        compose.onNodeWithText("Family").performClick()
        waitFor("Parents of Amit")

        // Dadi said "I'm fine" this morning, and Amit is one of those told.
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Kamla Sharma is fine today", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // Two cousins are looking for a match.
        compose.onNodeWithText("💍 2 people in the family are looking for a match").performScrollTo().performClick()
        waitFor("Rohit Sharma")
        snap("37-app-rishte")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Parents of Amit")
        // The private shagun register.
        compose.onNodeWithText("Shagun").performClick()
        waitFor("Shagun register")
        snap("36-app-shagun")
        compose.onNodeWithText("Family").performClick()
        waitFor("Parents of Amit")

        compose.onNodeWithContentDescription("Suresh Sharma").performClick()
        waitFor("Children of Suresh")
        compose.onNodeWithContentDescription("Kamla Sharma").performClick()
        waitFor("Children of Kamla")
        snap("25-app-example-dadi")

        compose.onNodeWithText("QR code").performScrollTo().performClick()
        waitFor("This is only an example QR code; it joins nothing.")
        snap("26-app-example-qr")
        compose.onNodeWithContentDescription("Back").performClick()
        waitFor("Children of Kamla")
        compose.waitForIdle()

        compose.onNodeWithText("Close example").performScrollTo().performClick()
        waitFor("Start my family tree")
        snap("27-app-example-closed")
    }
}
