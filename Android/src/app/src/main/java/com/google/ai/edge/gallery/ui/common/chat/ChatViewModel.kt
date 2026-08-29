/*
 * Copyright 2025 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.ai.edge.gallery.ui.common.chat

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.ai.edge.gallery.agent.AgentRuntimeExecutor
import com.google.ai.edge.gallery.agent.sessions.LlmSessionManager
import com.google.ai.edge.gallery.common.processLlmResponse
import com.google.ai.edge.gallery.data.ChatSessionRepository
import com.google.ai.edge.gallery.data.ConfigKeys
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.proto.AudioMessageProto
import com.google.ai.edge.gallery.proto.ChatMessageProto
import com.google.ai.edge.gallery.proto.ChatSessionProto
import com.google.ai.edge.gallery.proto.ChatSideProto
import com.google.ai.edge.gallery.ui.llmchat.LlmChatModelHelper
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private const val TAG = "AGChatViewModel"

data class ChatUiState(
  /** Indicates whether the runtime is currently processing a message. */
  val inProgress: Boolean = false,

  /** Indicates whether the session is being reset. */
  val isResettingSession: Boolean = false,

  /**
   * Indicates whether the model is preparing (before outputting any result and after initializing).
   */
  val preparing: Boolean = false,

  /** A map of model names to lists of chat messages. */
  val messagesByModel: Map<String, MutableList<ChatMessage>> = mapOf(),

  /** A map of model names to the currently streaming chat message. */
  val streamingMessagesByModel: Map<String, ChatMessage> = mapOf(),

)

/**
 * ViewModel responsible for managing the chat UI state and handling chat-related operations.
 *
 * @property chatSessionRepository Optional repository for persisting and retrieving chat sessions.
 * @property runtimeExecutor Optional [AgentRuntimeExecutor] to delegate inference.
 * @property llmSessionManager Optional [LlmSessionManager] to delegate session management and
 *   persistence.
 */
abstract class ChatViewModel(
  val chatSessionRepository: ChatSessionRepository? = null,
  open val runtimeExecutor: AgentRuntimeExecutor? = null,
  open val llmSessionManager: LlmSessionManager? = null,
) : ViewModel() {
  private var _currentSessionId: String = UUID.randomUUID().toString()

  /**
   * The identifier for the current active chat session.
   *
   * Delegates to the underlying [runtimeExecutor.activeSessionId] if initialized, or falls back to
   * the local session identifier.
   */
  var currentSessionId: String
    get() = runtimeExecutor?.activeSessionId ?: _currentSessionId
    set(value) {
      _currentSessionId = value
    }

  private val _uiState = MutableStateFlow(createUiState())
  val uiState = _uiState.asStateFlow()

  val historySessions: StateFlow<List<ChatSessionProto>> =
    chatSessionRepository
      ?.chatSessions
      ?.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
      ) ?: MutableStateFlow(emptyList())

  fun addMessage(model: Model, message: ChatMessage) {
    isLoopAbortedMap[model.name] = false
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    newMessagesByModel[model.name] = newMessages
    // Remove prompt template message if it is the current last message.
    if (newMessages.size > 0 && newMessages.last().type == ChatMessageType.PROMPT_TEMPLATES) {
      newMessages.removeAt(newMessages.size - 1)
    }
    newMessages.add(message)
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun deleteMessage(model: Model, message: ChatMessage) {
    val curMessages = _uiState.value.messagesByModel[model.name]?.toMutableList() ?: return
    val index = curMessages.indexOf(message)
    if (index >= 0) {
      if (message is ChatMessageText && message.side == ChatSide.AGENT && index > 0) {
        val prevMsg = curMessages[index - 1]
        if (prevMsg is ChatMessageThinking) {
          curMessages.removeAt(index - 1)
        }
      }
      curMessages.remove(message)

      val newMap = _uiState.value.messagesByModel.toMutableMap()
      newMap[model.name] = curMessages
      _uiState.update { it.copy(messagesByModel = newMap) }
    }
  }


  fun editMessageContent(model: Model, message: ChatMessageText, newContent: String) {
    val curMessages = _uiState.value.messagesByModel[model.name]?.toMutableList() ?: return
    val index = curMessages.indexOf(message)
    if (index >= 0) {
      curMessages[index] = ChatMessageText(
        content = newContent,
        side = message.side,
        latencyMs = message.latencyMs,
        isMarkdown = message.isMarkdown,
        accelerator = message.accelerator,
        hideSenderLabel = message.hideSenderLabel,
      )
      val newMap = _uiState.value.messagesByModel.toMutableMap()
      newMap[model.name] = curMessages
      _uiState.update { it.copy(messagesByModel = newMap) }
    }
    setIsResettingSession(true)
  }

  fun truncateAndGetPromptForRegenerate(model: Model, agentMessage: ChatMessage): ChatMessageText? {
    val curMessages = _uiState.value.messagesByModel[model.name]?.toMutableList() ?: return null
    val index = curMessages.indexOf(agentMessage)
    if (index >= 0) {
      var cutIndex = index
      if (index > 0 && curMessages[index - 1] is ChatMessageThinking) {
        cutIndex = index - 1
      }

      var userPrompt: ChatMessageText? = null
      for (i in (cutIndex - 1) downTo 0) {
        val msg = curMessages[i]
        if (msg is ChatMessageText && msg.side == ChatSide.USER) {
          userPrompt = msg
          break
        }
      }

      val truncated = curMessages.subList(0, cutIndex).toMutableList()
      val newMap = _uiState.value.messagesByModel.toMutableMap()
      newMap[model.name] = truncated
      _uiState.update { it.copy(messagesByModel = newMap) }
      return userPrompt
    }
    return null
  }

  fun truncateAfterUserMessage(model: Model, userMessage: ChatMessageText) {
    val curMessages = _uiState.value.messagesByModel[model.name]?.toMutableList() ?: return
    val index = curMessages.indexOf(userMessage)
    if (index >= 0) {
      val truncated = curMessages.subList(0, index + 1).toMutableList()
      val newMap = _uiState.value.messagesByModel.toMutableMap()
      newMap[model.name] = truncated
      _uiState.update { it.copy(messagesByModel = newMap) }
    }
  }

  fun insertMessageAfter(model: Model, anchorMessage: ChatMessage, messageToAdd: ChatMessage) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    newMessagesByModel[model.name] = newMessages
    // Find the index of the anchor message
    val anchorIndex = newMessages.indexOf(anchorMessage)
    if (anchorIndex != -1) {
      // Insert the new message after the anchor message
      newMessages.add(anchorIndex + 1, messageToAdd)
    }
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun removeMessageAt(model: Model, index: Int) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList()
    if (newMessages != null) {
      newMessagesByModel[model.name] = newMessages
      if (index >= 0 && index < newMessages.size) {
        newMessages.removeAt(index)
      }
    }
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun removeLastMessage(model: Model) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.size > 0) {
      newMessages.removeAt(newMessages.size - 1)
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun clearAllMessages(model: Model) {
    _uiState.update { state ->
      state.copy(
        messagesByModel = state.messagesByModel + (model.name to mutableListOf()),
      )
    }
  }

  fun getLastMessage(model: Model): ChatMessage? {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).lastOrNull()
  }

  fun getLastMessageWithType(model: Model, type: ChatMessageType): ChatMessage? {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).lastOrNull { it.type == type }
  }

  fun getLastMessageWithTypeAndSide(
    model: Model,
    type: ChatMessageType,
    side: ChatSide,
  ): ChatMessage? {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).lastOrNull {
      it.type == type && it.side == side
    }
  }

  fun updateLastThinkingMessageContentIncrementally(model: Model, partialContent: String) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.isNotEmpty()) {
      val lastMessage = newMessages.last()
      if (lastMessage is ChatMessageThinking) {
        val newContent = processLlmResponse(response = "${lastMessage.content}${partialContent}")
        val newLastMessage =
          ChatMessageThinking(
            content = newContent,
            inProgress = lastMessage.inProgress,
            side = lastMessage.side,
            hideSenderLabel = lastMessage.hideSenderLabel,
            accelerator = lastMessage.accelerator,
          )
        newMessages.removeAt(newMessages.size - 1)
        newMessages.add(newLastMessage)
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  private val UNIVERSAL_WORD_LOOP_REGEX =
    Regex("(?i)(\\b[\\p{L}]{2,}\\b)(?:[\\s\\-_,.]*\\1){20,}")
  private val PHRASE_LOOP_REGEX =
    Regex("(?i)(\\b[\\p{L}]{2,}[\\s\\-]+[\\p{L}]{2,}\\b)(?:[\\s\\-_,.]*\\1){10,}")
  private val LETTER_LOOP_REGEX =
    Regex("([\\p{L}])(?:\\1|[\\s\\-_,.]\\1){50,}")
  private val isLoopAbortedMap = mutableMapOf<String, Boolean>()

  fun updateLastTextMessageContentIncrementally(
    model: Model,
    partialContent: String,
    latencyMs: Float,
  ) {
    if (isLoopAbortedMap[model.name] == true) {
      return
    }

    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.isNotEmpty()) {
      val lastMessage = newMessages.last()
      if (lastMessage is ChatMessageText) {
        val combinedText = "${lastMessage.content}${partialContent}"
        if (
          UNIVERSAL_WORD_LOOP_REGEX.containsMatchIn(combinedText) ||
          PHRASE_LOOP_REGEX.containsMatchIn(combinedText) ||
          LETTER_LOOP_REGEX.containsMatchIn(combinedText)
        ) {
          isLoopAbortedMap[model.name] = true

          LlmChatModelHelper.stopResponse(model)

          val cleanedText = combinedText
            .replace(UNIVERSAL_WORD_LOOP_REGEX, "$1")
            .replace(PHRASE_LOOP_REGEX, "$1")
            .replace(LETTER_LOOP_REGEX, "$1")
            .trimEnd('-', ' ', ',', '.', '—')

          val patchedContent = "$cleanedText... "
          val newLastMessage =
            ChatMessageText(
              content = processLlmResponse(response = patchedContent),
              side = lastMessage.side,
              latencyMs = latencyMs,
              accelerator = lastMessage.accelerator,
              hideSenderLabel = lastMessage.hideSenderLabel,
            )
          newMessages[newMessages.size - 1] = newLastMessage
          newMessagesByModel[model.name] = newMessages
          _uiState.update { it.copy(messagesByModel = newMessagesByModel, inProgress = false) }
          return
        }

        val newContent = processLlmResponse(response = combinedText)
        val newLastMessage =
          ChatMessageText(
            content = newContent,
            side = lastMessage.side,
            latencyMs = latencyMs,
            accelerator = lastMessage.accelerator,
            hideSenderLabel = lastMessage.hideSenderLabel,
          )
        newMessages[newMessages.size - 1] = newLastMessage
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun updateLastTextMessageLlmBenchmarkResult(
    model: Model,
    llmBenchmarkResult: ChatMessageBenchmarkLlmResult,
  ) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.size > 0) {
      val lastMessage = newMessages.last()
      if (lastMessage is ChatMessageText) {
        lastMessage.llmBenchmarkResult = llmBenchmarkResult
        newMessages.removeAt(newMessages.size - 1)
        newMessages.add(lastMessage)
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun replaceLastMessage(model: Model, message: ChatMessage, type: ChatMessageType) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.size > 0) {
      val index = newMessages.indexOfLast { it.type == type }
      if (index >= 0) {
        newMessages[index] = message
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun replaceMessage(model: Model, index: Int, message: ChatMessage) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (index >= 0 && index < newMessages.size) {
      newMessages[index] = message
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun updateStreamingMessage(model: Model, message: ChatMessage) {
    val newStreamingMessagesByModel = _uiState.value.streamingMessagesByModel.toMutableMap()
    newStreamingMessagesByModel[model.name] = message
    _uiState.update { it.copy(streamingMessagesByModel = newStreamingMessagesByModel) }
  }

  fun updateCollapsableProgressPanelMessage(
    model: Model,
    title: String,
    inProgress: Boolean,
    doneIcon: ImageVector,
    addItemTitle: String,
    addItemDescription: String,
    customData: Any? = null,
  ) {
    val accelerator = model.getStringConfigValue(key = ConfigKeys.ACCELERATOR, defaultValue = "")
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()

    val createNewCollapsableMessage = {
      ChatMessageCollapsableProgressPanel(
        title = title,
        inProgress = inProgress,
        doneIcon = doneIcon,
        items =
          if (addItemTitle.isNotEmpty()) {
            listOf(ProgressPanelItem(title = addItemTitle, description = addItemDescription))
          } else {
            listOf()
          },
        accelerator = accelerator,
        customData = customData,
      )
    }

    if (newMessages.isNotEmpty() && newMessages.last() is ChatMessageLoading) {
      newMessages.removeAt(newMessages.size - 1)
      newMessages.add(createNewCollapsableMessage())
    } else {
      val lastProgressPanelMessage =
        getLastMessageWithType(model = model, type = ChatMessageType.COLLAPSABLE_PROGRESS_PANEL)
      val lastProgressPanelMessageIndex = newMessages.indexOf(lastProgressPanelMessage)
      val lastUserTextMessage =
        getLastMessageWithTypeAndSide(
          model = model,
          type = ChatMessageType.TEXT,
          side = ChatSide.USER,
        )
      val lastUserTextMessageIndex = newMessages.indexOf(lastUserTextMessage)

      // If the last user text message is after the last progress panel message, insert the new
      // collapsable message after the last user text message.
      if (
        lastProgressPanelMessage != null &&
          lastUserTextMessage != null &&
          lastUserTextMessageIndex > lastProgressPanelMessageIndex
      ) {
        newMessages.add(lastUserTextMessageIndex + 1, createNewCollapsableMessage())
      }
      // If the last progress panel message is a collapsable progress panel, update it.
      else if (
        lastProgressPanelMessage != null &&
          lastProgressPanelMessage is ChatMessageCollapsableProgressPanel
      ) {
        val updatedMessage =
          ChatMessageCollapsableProgressPanel(
            title = title,
            accelerator = accelerator,
            inProgress = inProgress,
            doneIcon = doneIcon,
            items =
              lastProgressPanelMessage.items +
                if (addItemTitle.isNotEmpty()) {
                  listOf(ProgressPanelItem(title = addItemTitle, description = addItemDescription))
                } else {
                  listOf()
                },
            customData = lastProgressPanelMessage.customData,
            logMessages = lastProgressPanelMessage.logMessages,
          )
        newMessages[lastProgressPanelMessageIndex] = updatedMessage
      } else {
        // If none of the above conditions match (for example, the chat history for the
        // current model is empty after a model switch during skill execution),
        // simply append a new collapsable progress panel to show the running skill status.
        newMessages.add(createNewCollapsableMessage())
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun addLogMessageToLastCollapsableProgressPanel(model: Model, logMessage: LogMessage) {
    val newMessagesByModel = _uiState.value.messagesByModel.toMutableMap()
    val newMessages = newMessagesByModel[model.name]?.toMutableList() ?: mutableListOf()
    if (newMessages.isNotEmpty()) {
      val lastCollapsableIndex = newMessages.indexOfLast {
        it is ChatMessageCollapsableProgressPanel
      }
      if (lastCollapsableIndex != -1) {
        val lastMessage = newMessages[lastCollapsableIndex] as ChatMessageCollapsableProgressPanel
        val newLogMessages = lastMessage.logMessages + logMessage
        val updatedMessage =
          ChatMessageCollapsableProgressPanel(
            title = lastMessage.title,
            inProgress = lastMessage.inProgress,
            accelerator = lastMessage.accelerator,
            doneIcon = lastMessage.doneIcon,
            items = lastMessage.items,
            logMessages = newLogMessages,
            customData = lastMessage.customData,
          )
        newMessages[lastCollapsableIndex] = updatedMessage
      }
    }
    newMessagesByModel[model.name] = newMessages
    _uiState.update { it.copy(messagesByModel = newMessagesByModel) }
  }

  fun setInProgress(inProgress: Boolean) {
    _uiState.update { it.copy(inProgress = inProgress) }
  }

  fun setIsResettingSession(isResettingSession: Boolean) {
    _uiState.update { it.copy(isResettingSession = isResettingSession) }
  }

  fun setPreparing(preparing: Boolean) {
    _uiState.update { it.copy(preparing = preparing) }
  }

  fun addConfigChangedMessage(
    oldConfigValues: Map<String, Any>,
    newConfigValues: Map<String, Any>,
    model: Model,
  ) {
    Log.d(TAG, "Adding config changed message. Old: ${oldConfigValues}, new: $newConfigValues")
    val message =
      ChatMessageConfigValuesChange(
        model = model,
        oldValues = oldConfigValues,
        newValues = newConfigValues,
      )
    addMessage(message = message, model = model)
  }

  fun getMessageIndex(model: Model, message: ChatMessage): Int {
    return (_uiState.value.messagesByModel[model.name] ?: listOf()).indexOf(message)
  }

  private fun createUiState(): ChatUiState {
    return ChatUiState()
  }

  /**
   * Saves the current chat session to the data store.
   *
   * Extracts the first text message to use as the title, converts message models to protos, and
   * updates the persistent storage.
   *
   * @param sessionId Unique identifier for the session.
   * @param messages List of messages to save.
   * @param originalModel The model active when the session was created.
   * @param taskId The task associated with this session.
   */
  fun saveSession(
    sessionId: String,
    messages: List<ChatMessage>,
    originalModel: String,
    taskId: String,
    context: Context? = null,
  ) {
    val messagesSnapshot = messages.toList()
    viewModelScope.launch(Dispatchers.IO) {
      val protoMessages = messagesSnapshot.mapNotNull { msg ->
        val builder = ChatMessageProto.newBuilder()
        when (msg) {
          is ChatMessageText -> {
            builder
              .setMessageType("TEXT")
              .setContent(msg.content)
              .setSide(mapChatSide(msg.side))
              .setLatencyMs(msg.latencyMs)
              .setAccelerator(msg.accelerator)
              .setHideSenderLabel(msg.hideSenderLabel)
              .setIsMarkdown(msg.isMarkdown)
          }
          is ChatMessageThinking -> {
            builder
              .setMessageType("THINKING")
              .setContent(msg.content)
              .setSide(mapChatSide(msg.side))
              .setInProgress(msg.inProgress)
              .setAccelerator(msg.accelerator)
              .setHideSenderLabel(msg.hideSenderLabel)
          }
          is ChatMessageInfo -> {
            builder.setMessageType("INFO").setContent(msg.content).setSide(mapChatSide(msg.side))
          }
          is ChatMessageWarning -> {
            builder.setMessageType("WARNING").setContent(msg.content).setSide(mapChatSide(msg.side))
          }
          is ChatMessageError -> {
            builder.setMessageType("ERROR").setContent(msg.content).setSide(mapChatSide(msg.side))
          }
          is ChatMessageImage -> {
            builder
              .setMessageType("IMAGE")
              .setSide(mapChatSide(msg.side))
              .setLatencyMs(msg.latencyMs)
            synchronized(msg) {
              val cachedPaths = msg.persistedPaths
              if (cachedPaths != null) {
                builder.addAllImageFilePaths(cachedPaths)
              } else if (context != null) {
                msg.persistedPaths = buildList {
                  msg.bitmaps.forEachIndexed { index, bitmap ->
                    val fileName = "img_${sessionId}_${System.currentTimeMillis()}_$index.png"
                    val file = File(context.cacheDir, fileName)
                    FileOutputStream(file).use { fos ->
                      bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    add(file.absolutePath)
                    builder.addImageFilePaths(file.absolutePath)
                  }
                }
              }
            }
          }
          is ChatMessageAudioClip -> {
            builder
              .setMessageType("AUDIO_CLIP")
              .setSide(mapChatSide(msg.side))
              .setLatencyMs(msg.latencyMs)
            synchronized(msg) {
              val cachedPath = msg.persistedPath
              if (cachedPath != null) {
                val audioProto =
                  AudioMessageProto.newBuilder()
                    .setFilePath(cachedPath)
                    .setSampleRate(msg.sampleRate)
                    .build()
                builder.addAudioClips(audioProto)
              } else if (context != null) {
                val fileName = "audio_${sessionId}_${System.currentTimeMillis()}.pcm"
                val file = File(context.cacheDir, fileName)
                FileOutputStream(file).use { fos -> fos.write(msg.audioData) }
                msg.persistedPath = file.absolutePath
                val audioProto =
                  AudioMessageProto.newBuilder()
                    .setFilePath(file.absolutePath)
                    .setSampleRate(msg.sampleRate)
                    .build()
                builder.addAudioClips(audioProto)
              }
            }
          }
          else -> return@mapNotNull null
        }
        builder.build()
      }

      llmSessionManager?.saveSessionHistory(
        sessionId = sessionId,
        messages = protoMessages,
        originalModel = originalModel,
        taskId = taskId,
      )
    }
  }

  fun renameSession(sessionId: String, newTitle: String) {
    if (newTitle.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
      val currentSessions = historySessions.value
      val targetSession = currentSessions.find { it.sessionId == sessionId } ?: return@launch
      val updatedSession = targetSession.toBuilder().setTitle(newTitle.trim()).build()

      chatSessionRepository?.saveChatSession(updatedSession)
    }
  }

  /**
   * Deletes a chat session from persistent storage by its ID.
   *
   * @param sessionId The ID of the session to delete.
   */
  fun deleteSession(sessionId: String, context: Context? = null) {
    viewModelScope.launch(Dispatchers.IO) { llmSessionManager?.deleteSession(sessionId) }
  }

  /** Clears all saved chat sessions from persistent storage. */
  fun clearAllSessions(context: Context? = null) {
    viewModelScope.launch(Dispatchers.IO) { llmSessionManager?.clearAllSessions() }
  }

  fun restoreImportedSessions(sessions: List<ChatSessionProto>) {
    viewModelScope.launch(Dispatchers.IO) {
      for (session in sessions) {
        llmSessionManager?.saveSessionHistory(
          sessionId = session.sessionId,
          messages = session.messagesList,
          originalModel = session.originalModel,
          taskId = session.taskId,
        )
      }
    }
  }

  /** Maps the domain [ChatSide] enum to its corresponding proto representation. */
  private fun mapChatSide(side: ChatSide): ChatSideProto {
    return when (side) {
      ChatSide.USER -> ChatSideProto.CHAT_SIDE_USER
      ChatSide.AGENT -> ChatSideProto.CHAT_SIDE_MODEL
      ChatSide.SYSTEM -> ChatSideProto.CHAT_SIDE_SYSTEM
    }
  }
}
