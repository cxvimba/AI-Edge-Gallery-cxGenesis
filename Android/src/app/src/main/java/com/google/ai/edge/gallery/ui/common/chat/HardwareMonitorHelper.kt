package com.google.ai.edge.gallery.ui.common.chat

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

data class HardwareStats(
    val usedRamGb: Float = 0f,
    val totalRamGb: Float = 0f,
    val ramPercent: Float = 0f,
    val cpuUsagePercent: Int = 0,
)

@Composable
fun rememberLiveHardwareStats(context: Context): State<HardwareStats> {
    val statsState = remember { mutableStateOf(HardwareStats()) }

    LaunchedEffect(Unit) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val numCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        var lastCpuTime = Process.getElapsedCpuTime()
        var lastTime = SystemClock.uptimeMillis()

        while (isActive) {
            activityManager.getMemoryInfo(memInfo)
            val totalGb = memInfo.totalMem / (1024f * 1024f * 1024f)
            val availGb = memInfo.availMem / (1024f * 1024f * 1024f)
            val usedGb = totalGb - availGb
            val ramRatio = (usedGb / totalGb).coerceIn(0f, 1f)

            val curCpuTime = Process.getElapsedCpuTime()
            val curTime = SystemClock.uptimeMillis()
            val timeDelta = curTime - lastTime
            val cpuDelta = curCpuTime - lastCpuTime

            var cpuPercent = 0
            if (timeDelta > 0) {
                cpuPercent = ((cpuDelta.toDouble() / (timeDelta * numCores)) * 100).toInt().coerceIn(0, 100)
            }

            lastCpuTime = curCpuTime
            lastTime = curTime

            statsState.value = HardwareStats(
                usedRamGb = usedGb,
                totalRamGb = totalGb,
                ramPercent = ramRatio,
                cpuUsagePercent = cpuPercent,
            )

            delay(1500)
        }
    }

    return statsState
}
