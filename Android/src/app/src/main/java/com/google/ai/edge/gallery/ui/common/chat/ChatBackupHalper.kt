package com.google.ai.edge.gallery.ui.common.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.ai.edge.gallery.proto.ChatMessageProto
import com.google.ai.edge.gallery.proto.ChatSessionProto
import com.google.ai.edge.gallery.proto.ChatSideProto
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExportedMessage(
    val content: String,
    val side: String,
    val messageType: String,
    val imageRelativePaths: List<String> = emptyList(),
    val audioRelativePath: String? = null,
)

data class ExportedSession(
    val sessionId: String,
    val title: String,
    val taskId: String,
    val originalModel: String,
    val messages: List<ExportedMessage>,
)

object ChatBackupHelper {
    private val gson = Gson()

    fun exportAllSessions(context: Context, sessions: List<ChatSessionProto>) {
        if (sessions.isEmpty()) {
            Toast.makeText(context, "История чатов пуста", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val zipFileName = "AI_Gallery_Backup_$timeStamp.zip"
            val zipFile = File(context.cacheDir, zipFileName)
            val zipOut = ZipOutputStream(FileOutputStream(zipFile))

            val exportedSessions = mutableListOf<ExportedSession>()
            var mediaIndex = 1

            for (session in sessions) {
                val exportedMessages = mutableListOf<ExportedMessage>()

                for (msg in session.messagesList) {
                    val imageRelPaths = mutableListOf<String>()
                    var audioRelPath: String? = null

                    if (msg.imageFilePathsList.isNotEmpty()) {
                        for (imgPath in msg.imageFilePathsList) {
                            val imgFile = File(imgPath)
                            if (imgFile.exists()) {
                                val entryName = "media/images/img_${session.sessionId}_${mediaIndex++}_${imgFile.name}"
                                zipOut.putNextEntry(ZipEntry(entryName))
                                FileInputStream(imgFile).use { it.copyTo(zipOut) }
                                zipOut.closeEntry()
                                imageRelPaths.add(entryName)
                            }
                        }
                    }

                    if (msg.audioClipsList.isNotEmpty()) {
                        val audioPath = msg.audioClipsList.firstOrNull()?.filePath
                        if (audioPath != null) {
                            val audioFile = File(audioPath)
                            if (audioFile.exists()) {
                                val entryName = "media/audio/audio_${session.sessionId}_${mediaIndex++}_${audioFile.name}"
                                zipOut.putNextEntry(ZipEntry(entryName))
                                FileInputStream(audioFile).use { it.copyTo(zipOut) }
                                zipOut.closeEntry()
                                audioRelPath = entryName
                            }
                        }
                    }

                    exportedMessages.add(
                        ExportedMessage(
                            content = msg.content,
                            side = msg.side.name,
                            messageType = msg.messageType,
                            imageRelativePaths = imageRelPaths,
                            audioRelativePath = audioRelPath,
                        )
                    )
                }

                exportedSessions.add(
                    ExportedSession(
                        sessionId = session.sessionId,
                        title = session.title,
                        taskId = session.taskId,
                        originalModel = session.originalModel,
                        messages = exportedMessages,
                    )
                )
            }

            val jsonString = gson.toJson(exportedSessions)
            zipOut.putNextEntry(ZipEntry("backup_data.json"))
            zipOut.write(jsonString.toByteArray(Charsets.UTF_8))
            zipOut.closeEntry()

            zipOut.close()

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", zipFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Сохранить бэкап"))

        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Ошибка создания ZIP-бэкапа: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    fun restoreSessionsFromUri(
        context: Context,
        uri: Uri,
        onRestored: (List<ChatSessionProto>) -> Unit,
    ) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return
            val zipIn = ZipInputStream(inputStream)
            var entry: ZipEntry? = zipIn.nextEntry

            var jsonString: String? = null
            val extractedMediaMap = mutableMapOf<String, String>()

            val mediaDir = File(context.filesDir, "restored_media").apply { if (!exists()) mkdirs() }

            while (entry != null) {
                if (entry.name == "backup_data.json") {
                    jsonString = zipIn.bufferedReader(Charsets.UTF_8).readText()
                } else if (entry.name.startsWith("media/")) {
                    val destFile = File(mediaDir, File(entry.name).name)
                    FileOutputStream(destFile).use { out -> zipIn.copyTo(out) }
                    extractedMediaMap[entry.name] = destFile.absolutePath
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
            zipIn.close()

            if (jsonString == null) {
                Toast.makeText(context, "Некорректный архив: отсутствует backup_data.json", Toast.LENGTH_LONG).show()
                return
            }

            val type = object : TypeToken<List<ExportedSession>>() {}.type
            val importedList: List<ExportedSession> = gson.fromJson(jsonString, type)

            val protoList = importedList.map { imported ->
                val builder =
                    ChatSessionProto.newBuilder()
                        .setSessionId(imported.sessionId)
                        .setTitle(imported.title)
                        .setTaskId(imported.taskId)
                        .setOriginalModel(imported.originalModel)

                imported.messages.forEach { m ->
                    val sideProto =
                        try {
                            ChatSideProto.valueOf(m.side)
                        } catch (e: Exception) {
                            ChatSideProto.CHAT_SIDE_USER
                        }

                    val msgBuilder =
                        ChatMessageProto.newBuilder()
                            .setContent(m.content)
                            .setSide(sideProto)
                            .setMessageType(m.messageType)

                    m.imageRelativePaths.forEach { relPath ->
                        extractedMediaMap[relPath]?.let { absolutePath ->
                            msgBuilder.addImageFilePaths(absolutePath)
                        }
                    }

                    builder.addMessages(msgBuilder.build())
                }
                builder.build()
            }

            onRestored(protoList)
            Toast.makeText(context, "Успешно восстановлено диалогов: ${protoList.size}!", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Ошибка распаковки: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }
}
