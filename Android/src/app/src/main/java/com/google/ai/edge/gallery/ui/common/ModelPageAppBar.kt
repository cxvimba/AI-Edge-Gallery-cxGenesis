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

package com.google.ai.edge.gallery.ui.common

import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.BuildConfig
import com.google.ai.edge.gallery.GalleryEvent
import com.google.ai.edge.gallery.R
import com.google.ai.edge.gallery.customtasks.agentchat.agentSkillTopK
import com.google.ai.edge.gallery.customtasks.agentchat.agentSkillTopKAdjusted
import com.google.ai.edge.gallery.data.BuiltInTaskId
import com.google.ai.edge.gallery.data.ConfigKeys
import com.google.ai.edge.gallery.data.Model
import com.google.ai.edge.gallery.data.ModelCapability
import com.google.ai.edge.gallery.data.ModelDownloadStatusType
import com.google.ai.edge.gallery.data.RuntimeType
import com.google.ai.edge.gallery.data.Task
import com.google.ai.edge.gallery.data.convertValueToTargetType
import com.google.ai.edge.gallery.firebaseAnalytics
import com.google.ai.edge.gallery.ui.common.chat.WallpaperDialog
import com.google.ai.edge.gallery.ui.modelmanager.ModelInitializationStatusType
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPageAppBar(
  task: Task,
  model: Model,
  modelManagerViewModel: ModelManagerViewModel,
  onBackClicked: () -> Unit,
  onModelSelected: (prev: Model, cur: Model) -> Unit,
  inProgress: Boolean,
  modelPreparing: Boolean,
  modifier: Modifier = Modifier,
  hideModelSelector: Boolean = false,
  useThemeColor: Boolean = false,
  onConfigChanged: (oldConfigValues: Map<String, Any>, newConfigValues: Map<String, Any>) -> Unit =
    { _, _ ->
    },
  allowEditingSystemPrompt: Boolean = false,
  curSystemPrompt: String = "",
  onSystemPromptChanged: (String) -> Unit = {},
  shouldShowHistoryButton: Boolean = false,
  onHistoryClicked: (Model) -> Unit = {},
  onExportClicked: () -> Unit = {},
) {
  var showConfigDialog by remember { mutableStateOf(false) }
  var showWallpaperDialog by remember { mutableStateOf(false) }

  val modelManagerUiState by modelManagerViewModel.uiState.collectAsState()
  val context = LocalContext.current
  val curDownloadStatus = modelManagerUiState.modelDownloadStatus[model.name]
  val modelInitializationStatus = modelManagerUiState.modelInitializationStatus[model.name]
  val isModelInitializing =
    modelInitializationStatus?.status == ModelInitializationStatusType.INITIALIZING
  val isModelInitialized =
    modelInitializationStatus?.status == ModelInitializationStatusType.INITIALIZED

  CenterAlignedTopAppBar(
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val tintColor =
          if (useThemeColor) MaterialTheme.colorScheme.onSurface
          else getTaskIconColor(task = task)
        Icon(
          task.icon ?: ImageVector.vectorResource(task.iconVectorResourceId!!),
          tint = tintColor,
          modifier = Modifier.size(22.dp),
          contentDescription = null,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = task.label,
            style = MaterialTheme.typography.titleMedium,
            color = tintColor,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = " • cxGenesis",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    },
    modifier = modifier,
    navigationIcon = {
      val enableBackButton = !isModelInitializing && !inProgress
      IconButton(onClick = onBackClicked, enabled = enableBackButton) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = stringResource(R.string.cd_navigate_back_icon),
        )
      }
    },
    actions = {
      val downloadSucceeded = curDownloadStatus?.status == ModelDownloadStatusType.SUCCEEDED
      val showConfigButton = model.configs.isNotEmpty() && downloadSucceeded
      val isReady = !isModelInitializing && !inProgress && isModelInitialized
      var showMenu by remember { mutableStateOf(false) }

      Box(contentAlignment = Alignment.Center) {
        IconButton(
          onClick = { showMenu = true },
          enabled = isReady,
          modifier = Modifier.size(40.dp).alpha(if (!isReady) 0.5f else 1f),
        ) {
          Icon(
            imageVector = Icons.Rounded.GridView,
            contentDescription = "Меню действий",
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
          )
        }

        DropdownMenu(
          expanded = showMenu,
          onDismissRequest = { showMenu = false },
          shape = RoundedCornerShape(12.dp),
        ) {
          if (downloadSucceeded) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_export_markdown)) },
              leadingIcon = {
                Icon(
                  Icons.Rounded.Share,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
              },
              onClick = {
                showMenu = false
                onExportClicked()
              },
            )
          }

          if (showConfigButton) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_model_settings)) },
              leadingIcon = {
                Icon(
                  Icons.Rounded.Tune,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
              },
              onClick = {
                showMenu = false
                showConfigDialog = true
              },
            )
          }

          if (downloadSucceeded && shouldShowHistoryButton) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.menu_chat_history)) },
              leadingIcon = {
                Icon(
                  Icons.Rounded.History,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
              },
              onClick = {
                showMenu = false
                onHistoryClicked(model)
              },
            )
          }

          DropdownMenuItem(
            text = { Text(stringResource(R.string.menu_chat_wallpaper)) },
            leadingIcon = {
              Icon(
                Icons.Rounded.Image,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            onClick = {
              showMenu = false
              showWallpaperDialog = true
            },
          )
        }
      }
    },
  )

  if (showConfigDialog) {
    val modelConfigs = model.configs.toMutableList()
    if (task.id != BuiltInTaskId.LLM_TINY_GARDEN) {
      modelConfigs.removeIf { it.key == ConfigKeys.RESET_CONVERSATION_TURN_COUNT }
    }
    if (!task.allowCapability(ModelCapability.LLM_THINKING, model)) {
      modelConfigs.removeIf { it.key == ConfigKeys.ENABLE_THINKING }
    }
    var supportsSpeculativeDecoding = false
    try {
      com.google.ai.edge.litertlm.Capabilities(model.getPath(context)).use {
        supportsSpeculativeDecoding = it.hasSpeculativeDecodingSupport()
      }
    } catch (e: Exception) {
      // Ignore
    }
    if (
      !supportsSpeculativeDecoding ||
      !task.allowCapability(ModelCapability.SPECULATIVE_DECODING, model)
    ) {
      modelConfigs.removeIf { it.key == ConfigKeys.ENABLE_SPECULATIVE_DECODING }
    }
    ConfigDialog(
      title = stringResource(R.string.config_dialog_title),
      configs = modelConfigs,
      initialValues = model.configValues,
      onDismissed = { showConfigDialog = false },
      onOk = { curConfigValues, oldSystemPrompt, newSystemPrompt ->
        showConfigDialog = false
        var same = true
        var needReinitialization = false
        for (config in modelConfigs) {
          val key = config.key.label
          val oldValue =
            convertValueToTargetType(
              value = model.configValues.getValue(key),
              valueType = config.valueType,
            )
          val newValue =
            convertValueToTargetType(
              value = curConfigValues.getValue(key),
              valueType = config.valueType,
            )
          if (oldValue != newValue) {
            same = false
            if (config.needReinitialization) {
              needReinitialization = true
            }
            break
          }
        }
        val systemPromptChanged = newSystemPrompt != oldSystemPrompt

        if (!same || systemPromptChanged) {
          firebaseAnalytics?.logEvent(
            GalleryEvent.MODEL_CONFIG_CHANGE.id,
            Bundle().apply {
              putString("model_id", model.name)
              putString("capability_name", task.id)
              putString("model_version", model.version)
              putString("app_version", BuildConfig.VERSION_NAME)
            },
          )
        }

        if (same) {
          if (systemPromptChanged) {
            onSystemPromptChanged(newSystemPrompt)
          }
          return@ConfigDialog
        }

        val oldConfigValues = model.configValues
        model.prevConfigValues = oldConfigValues
        model.configValues = curConfigValues
        if (task.id == BuiltInTaskId.LLM_AGENT_CHAT) {
          model.agentSkillTopKAdjusted = true
          model.agentSkillTopK = curConfigValues[ConfigKeys.TOPK.label]
        }
        modelManagerViewModel.updateConfigValuesUpdateTrigger()

        if (!task.handleModelConfigChangesInTask) {
          if (needReinitialization) {
            modelManagerViewModel.initializeModel(
              context = context,
              task = task,
              model = model,
              force = true,
              onDone = {
                if (oldSystemPrompt != newSystemPrompt) {
                  onSystemPromptChanged(newSystemPrompt)
                }
              },
            )
          }
          onConfigChanged(oldConfigValues, model.configValues)
        }
      },
      showSystemPromptEditorTab =
        allowEditingSystemPrompt && model.runtimeType != RuntimeType.AICORE,
      defaultSystemPrompt = task.defaultSystemPrompt,
      curSystemPrompt = curSystemPrompt,
    )
  }

  if (showWallpaperDialog) {
    WallpaperDialog(
      onDismiss = { showWallpaperDialog = false },
      onWallpaperChanged = {
        // Игнорчик
      },
    )
  }
}