package com.example.whatsAppClone.assist

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import com.example.whatsAppClone.viewmodels.Message
import com.google.mlkit.nl.entityextraction.*
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.smartreply.SmartReply
import com.google.mlkit.nl.smartreply.TextMessage
import com.google.mlkit.nl.translate.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone

internal object DeviceAssist {
    suspend fun replies(messages: List<Message>, me: String): List<String> {
        val chat = messages.eligible().takeLast(10)
        if (chat.isEmpty() || chat.last().senderUid == me) return emptyList()
        val turns = chat.map {
            if (it.senderUid == me) TextMessage.createForLocalUser(it.message, it.timeStamp)
            else TextMessage.createForRemoteUser(it.message, it.timeStamp, "contact")
        }
        return SmartReply.getClient().use { engine ->
            engine.suggestReplies(turns).await().suggestions.map { it.text }.distinct().take(3)
        }
    }

    suspend fun language(text: String): String =
        LanguageIdentification.getClient().use { it.identifyLanguage(text).await() }

    suspend fun translate(text: String, source: String, target: String): String {
        val from = TranslateLanguage.fromLanguageTag(source)
            ?: throw AssistIssue("Choose a supported source language.")
        if (from == target) throw AssistIssue("Choose a different target language.")
        val options = TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(target).build()
        return Translation.getClient(options).use {
            it.downloadModelIfNeeded().await()
            it.translate(text).await()
        }
    }

    suspend fun deadlines(text: String, reference: Long): List<Long> {
        val options = EntityExtractorOptions.Builder(EntityExtractorOptions.ENGLISH).build()
        val input = EntityExtractionParams.Builder(text)
            .setEntityTypesFilter(setOf(Entity.TYPE_DATE_TIME))
            .setReferenceTime(reference).setPreferredLocale(Locale.ENGLISH)
            .setReferenceTimeZone(TimeZone.getDefault()).build()
        return EntityExtraction.getClient(options).use { client ->
            client.downloadModelIfNeeded().await()
            client.annotate(input).await().flatMap { it.entities }
                .filter { it.type == Entity.TYPE_DATE_TIME }
                .mapNotNull { it.asDateTimeEntity()?.timestampMillis }
                .filter { it > System.currentTimeMillis() }.distinct().sorted().take(5)
        }
    }

    suspend fun scan(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = maxOf(info.size.height, info.size.width)
            if (side > 2048) decoder.setTargetSampleSize((side + 2047) / 2048)
        }
        try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use {
                it.process(InputImage.fromBitmap(bitmap, 0)).await().text.trim()
            }
        } catch (e: com.google.mlkit.common.MlKitException) {
            if (e.errorCode == com.google.mlkit.common.MlKitException.UNAVAILABLE) {
                throw AssistIssue("Scanner unavailable. Connect to the internet, check Google Play services and retry after the scanner downloads.")
            }
            throw AssistIssue("Could not scan this photo. Check Google Play services or try another image.")
        }
    }
}
