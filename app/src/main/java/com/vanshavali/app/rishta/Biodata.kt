package com.vanshavali.app.rishta

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.vanshavali.app.R
import com.vanshavali.app.ui.INSTALL_URL
import com.vanshavali.app.ui.Phones
import com.vanshavali.core.graph.FamilyGraph
import com.vanshavali.core.model.Person
import com.vanshavali.core.rishta.Rishta
import java.io.File
import java.time.LocalDate

/**
 * A marriage biodata as a picture, the way families send them on WhatsApp: the person's details,
 * then their family (parents, grandparents, brothers and sisters, uncles and aunts) filled in
 * from the tree.
 */
object Biodata {
    private const val WIDTH = 1080
    private const val MARGIN = 72f
    private val SAFFRON = Color.rgb(0xE6, 0x7E, 0x22)
    private val MAROON = Color.rgb(0x7B, 0x1F, 0x1F)
    private val INK = Color.rgb(0x2B, 0x22, 0x1C)
    private val CREAM = Color.rgb(0xFF, 0xF8, 0xEC)

    /** The lines of the biodata, as (label, value), grouped in sections. */
    fun sections(context: Context, graph: FamilyGraph, person: Person, profile: RishtaProfile, year: Int): List<Pair<String, List<Pair<String, String>>>> {
        fun s(id: Int, vararg args: Any) = context.getString(id, *args)
        fun name(p: Person?): String? = p?.let { if (it.isLiving) it.displayName else s(R.string.late_prefix) + " " + it.displayName }
        fun names(list: List<Person>): String? = list.takeIf { it.isNotEmpty() }?.joinToString(", ") { name(it)!! }
        val age = Rishta.age(person, year)
        val born = listOfNotNull(
            person.birthDay?.let { d -> person.birthMonth?.let { m -> "$d ${java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())}" } },
            person.birthYear?.toString(),
        ).joinToString(" ")
        val about = listOf(
            s(R.string.biodata_born) to listOfNotNull(born.takeIf { it.isNotBlank() }, age?.let { s(R.string.biodata_age, it) }).joinToString(" · "),
            s(R.string.rishta_height) to profile.height,
            s(R.string.rishta_education) to profile.education,
            s(R.string.rishta_work) to profile.work,
            s(R.string.rishta_city) to profile.city,
        ).filter { it.second.isNotBlank() }
        val f = Rishta.family(graph, person.id)
        fun siblings(list: List<com.vanshavali.core.rishta.Sibling>) = list.takeIf { it.isNotEmpty() }?.joinToString(", ") {
            it.person.givenName + if (it.married) " (" + s(R.string.biodata_married) + ")" else ""
        }
        val family = listOfNotNull(
            name(f.father)?.let { s(R.string.biodata_father) to it },
            name(f.mother)?.let { s(R.string.biodata_mother) to it },
            listOfNotNull(name(f.dada), name(f.dadi)).takeIf { it.isNotEmpty() }?.let { s(R.string.biodata_dada) to it.joinToString(", ") },
            listOfNotNull(name(f.nana), name(f.nani)).takeIf { it.isNotEmpty() }?.let { s(R.string.biodata_nana) to it.joinToString(", ") },
            siblings(f.brothers)?.let { s(R.string.biodata_brothers) to it },
            siblings(f.sisters)?.let { s(R.string.biodata_sisters) to it },
            names(f.chacha)?.let { s(R.string.biodata_chacha) to it },
            names(f.bua)?.let { s(R.string.biodata_bua) to it },
            names(f.mama)?.let { s(R.string.biodata_mama) to it },
            names(f.mausi)?.let { s(R.string.biodata_mausi) to it },
        )
        val more = listOf(
            s(R.string.rishta_about) to profile.about,
            s(R.string.rishta_looking_for) to profile.lookingFor,
        ).filter { it.second.isNotBlank() }
        val contact = listOfNotNull(
            profile.contactName.takeIf { it.isNotBlank() }?.let { s(R.string.rishta_contact_name) to (it + (profile.contactPhone.takeIf { p -> p.isNotBlank() }?.let { p -> "  ·  " + Phones.pretty(p) } ?: "")) },
        )
        return listOf(
            s(R.string.biodata_personal) to about,
            s(R.string.biodata_family) to family,
            s(R.string.biodata_more) to more,
            s(R.string.biodata_contact) to contact,
        ).filter { it.second.isNotEmpty() }
    }

    fun draw(context: Context, graph: FamilyGraph, person: Person, profile: RishtaProfile, photo: ByteArray?, year: Int = LocalDate.now().year): Bitmap {
        val sections = sections(context, graph, person, profile, year)
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = MAROON; textSize = 64f; typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) }
        val heading = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = SAFFRON; textSize = 40f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x6D, 0x5D, 0x50); textSize = 34f }
        val value = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 36f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x8A, 0x7A, 0x6A); textSize = 28f }
        val labelWidth = 300
        val photoSize = 300
        val photoBitmap = photo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        val textWidth = WIDTH - 2 * MARGIN.toInt()

        fun layout(text: String, paint: TextPaint, width: Int) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(4f, 1f).build()

        // Measure first, then draw.
        val headerTop = 150f
        val nameLayout = layout(person.displayName, title, textWidth - if (photoBitmap != null) photoSize + 40 else 0)
        var height = headerTop + maxOf(nameLayout.height.toFloat() + 40f, if (photoBitmap != null) photoSize + 40f else 0f)
        val rows = sections.map { (h, lines) ->
            h to lines.map { (l, v) -> layout(l, label, labelWidth - 20) to layout(v, value, textWidth - labelWidth) }
        }
        for ((_, lines) in rows) {
            height += 90f
            lines.forEach { (l, v) -> height += maxOf(l.height, v.height) + 22f }
        }
        height += 140f

        val bitmap = Bitmap.createBitmap(WIDTH, height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(CREAM)
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6f; color = SAFFRON }
        canvas.drawRoundRect(RectF(24f, 24f, WIDTH - 24f, height - 24f), 28f, 28f, border)
        border.strokeWidth = 2f; border.color = MAROON
        canvas.drawRoundRect(RectF(40f, 40f, WIDTH - 40f, height - 40f), 20f, 20f, border)
        val caption = context.getString(R.string.biodata_title)
        canvas.drawText(caption, (WIDTH - heading.measureText(caption)) / 2, 112f, heading)

        var y = headerTop
        canvas.save(); canvas.translate(MARGIN, y); nameLayout.draw(canvas); canvas.restore()
        if (photoBitmap != null) {
            val scale = maxOf(photoSize.toFloat() / photoBitmap.width, photoSize.toFloat() / photoBitmap.height)
            val w = photoSize / scale; val h = photoSize / scale
            val src = android.graphics.Rect(((photoBitmap.width - w) / 2).toInt(), ((photoBitmap.height - h) / 2).toInt(), ((photoBitmap.width + w) / 2).toInt(), ((photoBitmap.height + h) / 2).toInt())
            val dst = RectF(WIDTH - MARGIN - photoSize, y, WIDTH - MARGIN, y + photoSize)
            canvas.drawBitmap(photoBitmap, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawRect(dst, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 4f; color = SAFFRON })
        }
        y += maxOf(nameLayout.height.toFloat() + 40f, if (photoBitmap != null) photoSize + 40f else 0f)
        val rule = Paint().apply { color = SAFFRON; strokeWidth = 3f }
        for ((h, lines) in rows) {
            y += 30f
            canvas.drawText(h, MARGIN, y + 34f, heading)
            canvas.drawLine(MARGIN, y + 50f, WIDTH - MARGIN, y + 50f, rule)
            y += 60f
            for ((l, v) in lines) {
                canvas.save(); canvas.translate(MARGIN, y); l.draw(canvas); canvas.restore()
                canvas.save(); canvas.translate(MARGIN + labelWidth, y); v.draw(canvas); canvas.restore()
                y += maxOf(l.height, v.height) + 22f
            }
        }
        val footer = context.getString(R.string.biodata_footer, graph.size)
        canvas.drawText(footer, (WIDTH - small.measureText(footer)) / 2, height - 70f, small)
        return bitmap
    }

    /** Sends the biodata picture with a short message: WhatsApp if there, else any app. */
    fun share(context: Context, graph: FamilyGraph, person: Person, profile: RishtaProfile, photo: ByteArray?) {
        val bitmap = draw(context, graph, person, profile, photo)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "biodata-${person.id}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val text = context.getString(R.string.biodata_message, person.displayName, INSTALL_URL)
        val send = Intent(Intent.ACTION_SEND).setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(Intent(send).setPackage("com.whatsapp"))
        } catch (_: android.content.ActivityNotFoundException) {
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }
}
