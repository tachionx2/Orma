package com.tachionx.orma.sys

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tachionx.orma.core.Receipt
import com.tachionx.orma.data.Store
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Photos are read on the phone. Nothing is uploaded by Orma. */
object Vision {
    fun newPhoto(c: Context): Pair<File, Uri> { val f = File(File(c.filesDir, "photos").apply { mkdirs() }, "p${System.currentTimeMillis()}.jpg"); return f to FileProvider.getUriForFile(c, c.packageName + ".files", f) }

    /** Turns the picture upright and shrinks it, keeping one light copy. */
    fun prepare(c: Context, from: Uri, to: File): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; c.contentResolver.openInputStream(from)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0) return null
        var k = 1; while (max(o.outWidth, o.outHeight) / (k * 2) >= 2000) k *= 2
        val b = c.contentResolver.openInputStream(from)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = k }) } ?: return null
        val rot = c.contentResolver.openInputStream(from)?.use { ExifInterface(it).rotationDegrees } ?: 0
        val q = if (rot == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
        to.outputStream().use { q.compress(Bitmap.CompressFormat.JPEG, 82, it) }; return q
    }

    fun receipt(b: Bitmap, done: (Receipt.Found?) -> Unit) {
        val r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        r.process(InputImage.fromBitmap(b, 0)).addOnCompleteListener { t ->
            r.close(); if (!t.isSuccessful) { done(null); return@addOnCompleteListener }
            // name and price sit in different blocks: put back together what is on the same row
            val l = t.result.textBlocks.flatMap { it.lines }.mapNotNull { x -> x.boundingBox?.let { x.text to it } }.sortedBy { it.second.exactCenterY() }
            val rows = ArrayList<MutableList<Pair<String, android.graphics.Rect>>>()
            for (x in l) { val row = rows.lastOrNull(); if (row != null && abs(row.last().second.exactCenterY() - x.second.exactCenterY()) < x.second.height() * .55f) row.add(x) else rows.add(mutableListOf(x)) }
            done(Receipt.read(rows.map { r2 -> r2.sortedBy { it.second.left }.joinToString(" ") { it.first } }, Store.today()))
        }
    }

    // the general on-phone model knows only some dishes: these are suggestions to confirm, never a measurement
    private val MAP = mapOf("Pizza" to listOf("pizza"), "Bread" to listOf("pane"), "Sushi" to listOf("sushi"), "Cake" to listOf("torta"), "Cookie" to listOf("biscotti"), "Coffee" to listOf("caffe", "cappuccino"), "Cappuccino" to listOf("cappuccino"),
        "Fruit" to listOf("mela", "banana", "arancia"), "Vegetable" to listOf("insalata", "verdure grigliate"), "Salad" to listOf("insalata mista", "insalata"), "Hot dog" to listOf("hot dog"), "Hamburger" to listOf("hamburger", "cheeseburger"), "Sandwich" to listOf("pane", "toast"),
        "Fast food" to listOf("hamburger", "patatine fritte"), "French fries" to listOf("patatine fritte"), "Pasta" to listOf("pasta al pomodoro", "pasta"), "Spaghetti" to listOf("pasta al pomodoro"), "Lasagne" to listOf("lasagne"), "Pho" to listOf("noodles"), "Couscous" to listOf("couscous"),
        "Ice cream" to listOf("gelato"), "Gelato" to listOf("gelato"), "Wine" to listOf("vino"), "Beer" to listOf("birra"), "Juice" to listOf("succo"), "Meat" to listOf("manzo", "pollo"), "Steak" to listOf("manzo"), "Seafood" to listOf("gamberi", "merluzzo"), "Fish" to listOf("merluzzo", "salmone"),
        "Cheese" to listOf("formaggio"), "Egg" to listOf("uovo"), "Rice" to listOf("riso"), "Soup" to listOf("minestrone"), "Pie" to listOf("torta"), "Chocolate" to listOf("cioccolato"), "Croissant" to listOf("cornetto"), "Pancake" to listOf("pancake"), "Waffle" to listOf("waffle"), "Paella" to listOf("paella"), "Taco" to listOf("taco"))
    fun food(b: Bitmap, done: (List<String>) -> Unit) {
        val l = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(.45f).build())
        l.process(InputImage.fromBitmap(b, 0)).addOnCompleteListener { t -> l.close(); done(if (t.isSuccessful) t.result.sortedByDescending { it.confidence }.flatMap { MAP[it.text] ?: emptyList() }.distinct().take(6) else emptyList()) }
    }
}
