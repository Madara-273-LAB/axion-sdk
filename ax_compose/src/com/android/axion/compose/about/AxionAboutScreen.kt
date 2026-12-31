/*
 * Copyright (C) 2025 AxionOS & Project Matrixx
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.axion.compose.about

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.axion.compose.R
import com.android.axion.compose.dialog.AxAlertDialog
import com.android.axion.compose.rim.FlowingRim
import com.android.axion.compose.rim.rememberFlowingRim
import com.android.axion.compose.scaffold.AxionScaffold
import com.android.axion.deviceinfo.Battery
import com.android.axion.deviceinfo.BatteryReader
import com.android.axion.deviceinfo.BuildInfo
import com.android.axion.deviceinfo.DeviceInfoProvider
import com.android.axion.deviceinfo.HardwareInfo
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val CAMERAS = "cameras"
private const val MINUTE = 60_000L
private val PageWidth = 640.dp

@Composable
fun MatrixxAboutScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDeviceInfo: () -> Unit,
    onEditDeviceName: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var build by remember { mutableStateOf(DeviceInfoProvider.getBuildInfo(context)) }
    val hardware by
        produceState(DeviceInfoProvider.lastHardwareInfo) {
            value = withContext(Dispatchers.IO) { DeviceInfoProvider.getHardwareInfo(context) }
        }
    val battery by rememberBattery()
    val now by rememberMinutes()
    val rim = rememberFlowingRim()
    val facts = remember(context) { AboutFacts(context) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var renaming by rememberSaveable { mutableStateOf(false) }

    val background = pageColor()
    Surface(modifier = modifier.fillMaxSize(), color = background) {
        AxionScaffold(
            title = stringResource(R.string.about_phone_title),
            onBackClick = onNavigateBack,
            collapsedByDefault = false,
            containerColor = background,
        ) { insets ->
            Page(insets) {
                AboutHeader(build, now, rim)
                NameCard(build, rim) { renaming = true }
                // All of it at once, nothing may move when the hardware answers
                AnimatedVisibility(visible = hardware != null, enter = fadeIn()) {
                    Column {
                        hardware?.let { info ->
                            Hardware(info, battery, facts, rim, open) { key ->
                                open = key.takeIf { it != open }
                            }
                        }
                        val uptime = remember(now) { SystemClock.elapsedRealtime() }
                        AboutCard(rim, Modifier.fillMaxWidth()) {
                            DetailList(facts.system(build, uptime))
                        }
                        AllDetails(onNavigateToDeviceInfo)
                    }
                }
            }
        }
    }

    if (renaming) {
        DeviceNameDialog(
            currentName = build.deviceName,
            onConfirm = { name ->
                DeviceInfoProvider.setDeviceName(context, name)
                build = build.copy(deviceName = name)
                onEditDeviceName(name)
            },
            onDismiss = { renaming = false },
        )
    }
}

/** The one of the other pages of the settings, the theme of Compose has a slightly bluer one. */
@Composable
private fun pageColor(): Color =
    colorResource(
        if (isSystemInDarkTheme()) android.R.color.system_surface_container_dark
        else android.R.color.system_surface_container_light
    )

@Composable
private fun AllDetails(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(top = CardGap).heightIn(min = 54.dp),
    ) {
        Text(
            text = stringResource(R.string.about_see_all),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

/** Scrolls behind the navigation bar, and stays readable on a tablet. */
@Composable
private fun Page(insets: PaddingValues, content: @Composable () -> Unit) {
    val direction = LocalLayoutDirection.current
    Box(
        modifier =
            Modifier.fillMaxSize()
                .padding(
                    start = insets.calculateStartPadding(direction),
                    top = insets.calculateTopPadding(),
                    end = insets.calculateEndPadding(direction),
                )
                .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier.widthIn(max = PageWidth)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = insets.calculateBottomPadding() + 16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun NameCard(build: BuildInfo, rim: FlowingRim, onClick: () -> Unit) {
    AboutCard(rim, Modifier.fillMaxWidth().padding(bottom = CardGap), onClick = onClick) {
        Row(Modifier.padding(CardPadding), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = build.deviceName,
                    style =
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = build.model.joinToString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.about_rename_title),
                modifier = Modifier.padding(start = 12.dp).size(22.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Hardware(
    info: HardwareInfo,
    battery: Battery?,
    facts: AboutFacts,
    rim: FlowingRim,
    open: String?,
    onClick: (String) -> Unit,
) {
    Column {
        facts.rows(info, battery).forEach { row ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min).padding(bottom = CardGap),
                horizontalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                row.forEach { fact ->
                    FactCard(
                        fact = fact,
                        rim = rim,
                        open = open == fact.key,
                        onClick = { onClick(fact.key) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            row.forEach { Details(open == it.key, it.details) }
        }
        if (info.cameras.isNotEmpty()) {
            Cameras(info, facts, rim, open == CAMERAS) { onClick(CAMERAS) }
            Details(open == CAMERAS, facts.cameraDetails(info.cameras))
        }
    }
}

@Composable
private fun Cameras(
    info: HardwareInfo,
    facts: AboutFacts,
    rim: FlowingRim,
    open: Boolean,
    onClick: () -> Unit,
) {
    AboutCard(rim, Modifier.fillMaxWidth().padding(bottom = CardGap), onClick = onClick) {
        Column(Modifier.fillMaxWidth().circuit().padding(CardPadding)) {
            CardHeader(Icons.Outlined.CameraAlt, stringResource(R.string.about_cameras), open)
            Row(Modifier.padding(top = 12.dp)) {
                info.cameras.forEach { camera ->
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = facts.megapixels(camera),
                            style =
                                MaterialTheme.typography.headlineSmall.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = facts.shortName(camera.lens),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceNameDialog(
    currentName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(currentName) }
    AxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_rename_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    onConfirm(text.trim())
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.about_rename_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

/** The battery reports every change by itself. */
@Composable
private fun rememberBattery(): State<Battery?> {
    val context = LocalContext.current
    val changes = remember { IntentFilter(Intent.ACTION_BATTERY_CHANGED) }
    val battery = remember {
        val now = context.registerReceiver(null, changes)
        mutableStateOf(now?.let { BatteryReader.read(context, it) })
    }
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    battery.value = BatteryReader.read(context, intent)
                }
            }
        context.registerReceiver(receiver, changes)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return battery
}

/** The time, new with every minute. */
@Composable
private fun rememberMinutes(): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE - System.currentTimeMillis() % MINUTE)
            now.longValue = System.currentTimeMillis()
        }
    }
    return now
}
