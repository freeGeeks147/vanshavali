package com.vanshavali.app.feed

import android.content.Context
import com.vanshavali.app.R
import com.vanshavali.core.graph.RelationKind
import com.vanshavali.core.sample.ExampleFamilies as X

/** Made-up news for the example family, so people can see what the news page is like. */
object ExampleFeed {
    const val MY_UID = "example-me"

    fun create(context: Context, now: Long = System.currentTimeMillis()): MemoryFeedStore {
        fun s(id: Int) = context.getString(id)
        val hour = 3_600_000L
        val day = 24 * hour
        val posts = listOf(
            Post(
                "ex-bday", PostKind.BIRTHDAY, "u-suresh", "", personIds = listOf(X.KAMLA), years = 78,
                createdAt = now - 2 * hour,
                reactions = mapOf("u-suresh" to "🙏", "u-geeta" to "❤️", "u-mahesh" to "🙏", "u-priya" to "🙏", "u-rajesh" to "🎉"),
                commentCount = 3,
            ),
            Post(
                "ex-steps", PostKind.NEWS, "u-priya", "Priya Sharma", s(R.string.example_post_steps),
                personIds = listOf(X.AARAV), createdAt = now - 5 * hour,
                reactions = mapOf("u-suresh" to "❤️", "u-sunita" to "❤️", "u-kamla" to "🙏", "u-neha" to "🎉", "u-gopal" to "❤️"),
                commentCount = 1,
            ),
            Post("ex-joined", PostKind.JOINED, "u-neha", "Neha Joshi", personIds = listOf(X.NEHA), createdAt = now - day,
                reactions = mapOf("u-amit" to "😊", "u-sunita" to "❤️")),
            Post(
                "ex-added", PostKind.ADDED, "u-rajesh", "Rajesh Verma", personIds = listOf(X.HARI, X.KAMLA),
                relation = RelationKind.FATHER, createdAt = now - 2 * day, reactions = mapOf("u-kamla" to "🙏"),
            ),
            Post(
                "ex-remember", PostKind.REMEMBRANCE, "u-mahesh", "", personIds = listOf(X.RAMESH), createdAt = now - 3 * day,
                reactions = mapOf("u-suresh" to "🙏", "u-mahesh" to "🙏", "u-geeta" to "🙏", "u-kamla" to "🙏", "u-amit" to "🙏", "u-rohit" to "🙏"),
                commentCount = 1,
            ),
            Post(
                "ex-diwali", PostKind.NEWS, "u-suresh", "Suresh Sharma", s(R.string.example_post_diwali),
                createdAt = now - 4 * day, reactions = mapOf("u-anil" to "🎉", "u-mahesh" to "🎉", "u-vinod" to "😊"),
                commentCount = 2,
            ),
        )
        val comments = mapOf(
            "ex-bday" to listOf(
                Comment("c1", "u-suresh", "Suresh Sharma", s(R.string.example_comment_bday1), now - 110 * 60_000L),
                Comment("c2", "u-geeta", "Geeta Agarwal", s(R.string.example_comment_bday2), now - 90 * 60_000L),
                Comment("c3", "u-aarav", "Priya Sharma", s(R.string.example_comment_bday3), now - 30 * 60_000L),
            ),
            "ex-steps" to listOf(Comment("c4", "u-sunita", "Sunita Sharma", s(R.string.example_comment_steps), now - 4 * hour)),
            "ex-remember" to listOf(Comment("c5", "u-mahesh", "Mahesh Sharma", s(R.string.example_comment_remember), now - 3 * day + hour)),
            "ex-diwali" to listOf(
                Comment("c6", "u-anil", "Anil Gupta", s(R.string.example_comment_diwali1), now - 4 * day + 2 * hour),
                Comment("c7", "u-mahesh", "Mahesh Sharma", s(R.string.example_comment_diwali2), now - 4 * day + 3 * hour),
            ),
        )
        return MemoryFeedStore(MY_UID, posts, comments)
    }
}
