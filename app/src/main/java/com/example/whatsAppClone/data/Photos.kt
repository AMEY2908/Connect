package com.example.whatsAppClone.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.min

// Photos travel inside the profile, so they must stay small enough to load instantly.
const val PHOTO_SIDE = 320
const val PHOTO_LIMIT = 120_000

fun sampleSize(width: Int, height: Int, side: Int): Int {
    var sample = 1
    while (min(width, height) / (sample * 2) >= side) sample *= 2
    return sample
}

fun decodePhoto(value: String): Bitmap? = runCatching {
    val bytes = Base64.decode(value, Base64.DEFAULT)
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    options.inSampleSize = sampleSize(options.outWidth, options.outHeight, PHOTO_SIDE)
    options.inJustDecodeBounds = false
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}.getOrNull()

fun squarePhoto(source: Bitmap): Bitmap {
    val edge = min(source.width, source.height)
    val crop = Bitmap.createBitmap(source, (source.width - edge) / 2, (source.height - edge) / 2, edge, edge)
    return if (edge <= PHOTO_SIDE) crop else Bitmap.createScaledBitmap(crop, PHOTO_SIDE, PHOTO_SIDE, true)
}

fun encodePhoto(source: Bitmap): String = ByteArrayOutputStream().use {
    squarePhoto(source).compress(Bitmap.CompressFormat.JPEG, 82, it)
    Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP)
}

// Decode straight to the needed size instead of loading a full camera image into memory.
fun readPhoto(resolver: ContentResolver, uri: Uri): Bitmap =
    squarePhoto(ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height, PHOTO_SIDE))
    })
