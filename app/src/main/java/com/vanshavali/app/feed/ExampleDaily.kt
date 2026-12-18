package com.vanshavali.app.feed

import android.content.Context
import com.vanshavali.app.R
import com.vanshavali.app.care.Care
import com.vanshavali.app.care.MemoryCareStore
import com.vanshavali.app.cloud.Member
import com.vanshavali.app.cloud.Role
import com.vanshavali.app.rishta.MemoryRishtaStore
import com.vanshavali.app.rishta.RishtaProfile
import com.vanshavali.app.rishta.RishtaSuggestion
import com.vanshavali.app.shagun.MemoryShagunStore
import com.vanshavali.core.shagun.ShagunEntry
import com.vanshavali.core.shagun.ShagunWay.GAVE
import com.vanshavali.core.shagun.ShagunWay.RECEIVED
import java.time.LocalDate
import com.vanshavali.core.sample.ExampleFamilies as X

/** Made-up check-ins, shagun and matches for the example family. Amit ("example-me") is the user. */
object ExampleDaily {
    private const val ME = ExampleFeed.MY_UID

    /** Relatives of the example who "use the app", and who they are in the tree. */
    val members = listOf(
        Member("u-suresh", "Suresh Sharma", Role.OWNER, X.SURESH),
        Member(ME, "Amit Sharma", Role.EDITOR, X.AMIT),
        Member("u-kamla", "Kamla Sharma", Role.VIEWER, X.KAMLA),
        Member("u-sunita", "Sunita Sharma", Role.EDITOR, X.SUNITA),
        Member("u-mahesh", "Mahesh Sharma", Role.EDITOR, X.MAHESH),
        Member("u-geeta", "Geeta Agarwal", Role.EDITOR, X.GEETA),
        Member("u-priya", "Priya Sharma", Role.EDITOR, X.PRIYA),
        Member("u-rohit", "Rohit Sharma", Role.VIEWER, X.ROHIT),
        Member("u-vinod", "Vinod Agarwal", Role.EDITOR, X.VINOD),
        Member("u-mohan", "Mohan Gupta", Role.VIEWER, X.MOHAN),
    )

    fun care(now: Long = System.currentTimeMillis()) = MemoryCareStore(
        ME,
        listOf(
            Care(
                X.KAMLA, "Kamla Sharma", "u-kamla", 11 * 60,
                watchers = listOf("u-suresh", ME, "u-mahesh", "u-geeta"),
                startedBy = "u-suresh", startedByName = "Suresh Sharma",
                lastOk = now - 40 * 60_000L,
            ),
            Care(
                X.MOHAN, "Mohan Gupta", "u-mohan", 10 * 60,
                watchers = listOf("u-sunita"), startedBy = "u-sunita", startedByName = "Sunita Sharma",
                lastOk = now - 26 * 3_600_000L,
            ),
        ),
    )

    fun shagun(context: Context): MemoryShagunStore {
        fun s(id: Int) = context.getString(id)
        val wedding = s(R.string.example_occ_wedding)
        val naming = s(R.string.example_occ_naming)
        fun d(text: String) = LocalDate.parse(text)
        return MemoryShagunStore(
            listOf(
                ShagunEntry("x1", RECEIVED, "Kamla Sharma", 11000, occasion = wedding, date = d("2020-12-10"), personId = X.KAMLA),
                ShagunEntry("x2", RECEIVED, "Geeta Agarwal", 5100, s(R.string.example_gift_coin), wedding, d("2020-12-10"), X.GEETA),
                ShagunEntry("x3", RECEIVED, "Mohan Gupta", 5100, occasion = wedding, date = d("2020-12-10"), personId = X.MOHAN),
                ShagunEntry("x4", RECEIVED, "Sharma ji", 1100, occasion = wedding, date = d("2020-12-10")),
                ShagunEntry("x5", RECEIVED, "Verma ji", 2100, occasion = wedding, date = d("2020-12-10")),
                ShagunEntry("x6", RECEIVED, "Kamla Sharma", 2100, occasion = naming, date = d("2022-03-01"), personId = X.KAMLA),
                ShagunEntry("x7", RECEIVED, "Sharma ji", 501, s(R.string.example_gift_clothes), naming, d("2022-03-01")),
                ShagunEntry("x8", GAVE, "Gupta ji", 2100, occasion = s(R.string.example_occ_gupta), date = d("2024-02-14")),
                ShagunEntry("x9", GAVE, "Sharma ji", 1100, occasion = s(R.string.example_occ_sharma), date = d("2025-08-20")),
                ShagunEntry("x10", GAVE, "Karan Gupta", 501, occasion = s(R.string.example_occ_birthday), date = d("2025-11-02"), personId = X.KARAN),
            ),
        )
    }

    fun rishta(context: Context, now: Long = System.currentTimeMillis()): MemoryRishtaStore {
        fun s(id: Int) = context.getString(id)
        return MemoryRishtaStore(
            ME,
            profiles = listOf(
                RishtaProfile(
                    X.ROHIT, managers = listOf("u-mahesh", "u-rohit"),
                    education = s(R.string.example_rishta_rohit_edu), work = s(R.string.example_rishta_rohit_work),
                    city = s(R.string.example_rishta_rohit_city), height = "5' 10\"",
                    about = s(R.string.example_rishta_rohit_about), lookingFor = s(R.string.example_rishta_rohit_looking),
                    contactName = "Mahesh Sharma", contactPhone = "+919000000013", startedByName = "Mahesh Sharma",
                ),
                RishtaProfile(
                    X.ANANYA, managers = listOf("u-vinod"),
                    education = s(R.string.example_rishta_ananya_edu), work = s(R.string.example_rishta_ananya_work),
                    city = s(R.string.example_rishta_ananya_city), height = "5' 4\"",
                    about = s(R.string.example_rishta_ananya_about), lookingFor = "",
                    contactName = "Vinod Agarwal", contactPhone = "+919000000014", startedByName = "Vinod Agarwal",
                ),
            ),
            suggestions = mapOf(
                X.ROHIT to listOf(
                    RishtaSuggestion(
                        "ex-s1", ME, "Amit Sharma", "Shruti Tiwari", s(R.string.example_suggestion_about),
                        howKnown = s(R.string.example_suggestion_how), createdAt = now - 2 * 24 * 3_600_000L,
                    ),
                ),
            ),
        )
    }
}
