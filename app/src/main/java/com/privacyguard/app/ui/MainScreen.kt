package com.privacyguard.app.ui

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.privacyguard.app.R
import com.privacyguard.app.data.NormRect
import com.privacyguard.app.data.OverlaySettings
import com.privacyguard.app.data.PatternType
import com.privacyguard.app.data.ProtectionMode
import com.privacyguard.app.data.SettingsRepository
import com.privacyguard.app.data.ZoneShape
import com.privacyguard.app.overlay.OverlayCompat
import com.privacyguard.app.overlay.OverlayService
import com.privacyguard.app.overlay.PrivacyOverlayView
import com.privacyguard.app.tile.PrivacyTileService
import kotlin.math.roundToInt

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val settings by SettingsRepository.settings.collectAsStateWithLifecycle()
    val running by OverlayService.isRunning.collectAsStateWithLifecycle()
    val maxPassThrough = remember { OverlayCompat.maxPassThroughOpacity(context) }

    var hasOverlayPermission by remember { mutableStateOf(OverlayCompat.canDrawOverlays(context)) }
    var pendingStart by rememberSaveable { mutableStateOf(false) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(false) }

    // Filtrul funcționează și fără notificări; răspunsul nu cere nicio acțiune.
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val startProtection: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!OverlayService.start(context)) {
            Toast.makeText(context, R.string.start_failed, Toast.LENGTH_LONG).show()
        }
    }

    // Reverificăm permisiunea la fiecare revenire în aplicație (de ex. din Setări).
    LifecycleResumeEffect(Unit) {
        val granted = OverlayCompat.canDrawOverlays(context)
        hasOverlayPermission = granted
        if (granted && pendingStart) {
            pendingStart = false
            startProtection()
        }
        onPauseOrDispose { }
    }

    val onDrawZone: () -> Unit = {
        if (!hasOverlayPermission) {
            showPermissionDialog = true
        } else if (OverlayService.editZone(context)) {
            // Trimitem aplicația în fundal, ca zona să fie desenată peste aplicația de dedesubt.
            context.findActivity()?.moveTaskToBack(true)
        } else {
            Toast.makeText(context, R.string.start_failed, Toast.LENGTH_LONG).show()
        }
    }

    val onPowerClick: () -> Unit = {
        when {
            running -> OverlayService.stop(context)
            !hasOverlayPermission -> showPermissionDialog = true
            else -> startProtection()
        }
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            icon = {
                MaterialIcon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                )
            },
            title = { Text(stringResource(R.string.permission_title)) },
            text = { Text(stringResource(R.string.permission_text)) },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    pendingStart = true
                    openOverlayPermissionSettings(context)
                }) {
                    Text(stringResource(R.string.permission_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text(stringResource(R.string.permission_dialog_dismiss))
                }
            },
        )
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Header()

            if (!hasOverlayPermission) {
                PermissionCard(onGrant = { openOverlayPermissionSettings(context) })
            }

            PowerSection(running = running, mode = settings.mode, onClick = onPowerClick)

            ModeCard(selected = settings.mode) { mode ->
                SettingsRepository.update { it.copy(mode = mode) }
            }

            OpacityCard(opacity = settings.opacity, maxPassThrough = maxPassThrough)

            when (settings.mode) {
                ProtectionMode.PATTERN -> PatternCard(settings)
                ProtectionMode.CURTAIN -> CurtainCard(settings)
                ProtectionMode.SPOTLIGHT -> SpotlightCard(settings, onDrawZone = onDrawZone)
                ProtectionMode.DIM -> DimCard()
            }

            PreviewCard(
                settings = settings,
                appliedOpacity = OverlayCompat.effectiveOpacity(settings.opacity, maxPassThrough),
            )

            QuickSettingsCard()

            Spacer(Modifier.height(8.dp))
        }
    }
}

// ---------------------------------------------------------------------------
// Secțiuni
// ---------------------------------------------------------------------------

@Composable
private fun Header() {
    Column {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(R.string.app_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PermissionCard(onGrant: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.permission_text),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onGrant) {
                Text(stringResource(R.string.permission_button))
            }
        }
    }
}

@Composable
private fun PowerSection(running: Boolean, mode: ProtectionMode, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (running) scheme.primary else scheme.surfaceVariant,
        label = "powerContainer",
    )
    val content by animateColorAsState(
        targetValue = if (running) scheme.onPrimary else scheme.onSurfaceVariant,
        label = "powerContent",
    )
    val powerDescription = stringResource(R.string.power_cd)
    val stateText = stringResource(if (running) R.string.state_on else R.string.state_off)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = container,
            contentColor = content,
            shadowElevation = if (running) 8.dp else 2.dp,
            modifier = Modifier
                .size(176.dp)
                .semantics {
                    contentDescription = powerDescription
                    stateDescription = stateText
                    role = Role.Switch
                },
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MaterialIcon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(if (running) R.string.power_on else R.string.power_off),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Text(
            text = if (running) {
                stringResource(R.string.status_on, stringResource(mode.labelRes))
            } else {
                stringResource(R.string.status_off)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeCard(selected: ProtectionMode, onSelect: (ProtectionMode) -> Unit) {
    SectionCard(title = stringResource(R.string.section_mode)) {
        ProtectionMode.entries.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { mode ->
                    FilterChip(
                        selected = mode == selected,
                        onClick = { onSelect(mode) },
                        label = { Text(stringResource(mode.labelRes), maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Text(
            text = stringResource(selected.descriptionRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OpacityCard(opacity: Float, maxPassThrough: Float) {
    SectionCard(title = stringResource(R.string.section_opacity)) {
        LabeledSlider(
            label = null,
            valueText = stringResource(R.string.percent_value, (opacity * 100).roundToInt()),
            value = opacity,
            valueRange = 0f..OverlaySettings.MAX_OPACITY,
            steps = 17, // pași de 5%
            onValueChange = { v -> SettingsRepository.update(persist = false) { it.copy(opacity = v) } },
        )
        if (opacity > maxPassThrough + 0.001f) {
            Text(
                text = stringResource(R.string.opacity_capped_note, (maxPassThrough * 100).roundToInt()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PatternCard(settings: OverlaySettings) {
    SectionCard(title = stringResource(R.string.section_pattern)) {
        PatternType.entries.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { type ->
                    FilterChip(
                        selected = settings.pattern == type,
                        onClick = { SettingsRepository.update { it.copy(pattern = type) } },
                        label = { Text(stringResource(type.labelRes)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        LabeledSlider(
            label = stringResource(R.string.thickness_label),
            valueText = stringResource(R.string.dp_value, settings.lineThicknessDp.roundToInt()),
            value = settings.lineThicknessDp,
            valueRange = OverlaySettings.MIN_THICKNESS_DP..OverlaySettings.MAX_THICKNESS_DP,
            steps = (OverlaySettings.MAX_THICKNESS_DP - OverlaySettings.MIN_THICKNESS_DP).toInt() - 1,
            onValueChange = { v ->
                SettingsRepository.update(persist = false) {
                    it.copy(lineThicknessDp = v.roundToInt().toFloat())
                }
            },
        )

        LabeledSlider(
            label = stringResource(R.string.spacing_label),
            valueText = stringResource(R.string.dp_value, settings.lineSpacingDp.roundToInt()),
            value = settings.lineSpacingDp,
            valueRange = OverlaySettings.MIN_SPACING_DP..OverlaySettings.MAX_SPACING_DP,
            steps = (OverlaySettings.MAX_SPACING_DP - OverlaySettings.MIN_SPACING_DP).toInt() - 1,
            onValueChange = { v ->
                SettingsRepository.update(persist = false) {
                    it.copy(lineSpacingDp = v.roundToInt().toFloat())
                }
            },
        )
    }
}

@Composable
private fun CurtainCard(settings: OverlaySettings) {
    SectionCard(title = stringResource(R.string.section_curtain)) {
        LabeledSlider(
            label = stringResource(R.string.band_position),
            valueText = stringResource(R.string.percent_value, (settings.bandPosition * 100).roundToInt()),
            value = settings.bandPosition,
            valueRange = 0f..1f,
            startLabel = stringResource(R.string.band_top),
            endLabel = stringResource(R.string.band_bottom),
            onValueChange = { v ->
                SettingsRepository.update(persist = false) { it.withBandPosition(v) }
            },
        )

        LabeledSlider(
            label = stringResource(R.string.band_height),
            valueText = stringResource(R.string.percent_value, (settings.bandHeight * 100).roundToInt()),
            value = settings.bandHeight,
            valueRange = OverlaySettings.MIN_BAND_HEIGHT..OverlaySettings.MAX_BAND_HEIGHT,
            onValueChange = { v ->
                SettingsRepository.update(persist = false) { it.copy(bandHeight = v) }
            },
        )

        SwitchRow(
            title = stringResource(R.string.band_handle),
            description = stringResource(R.string.band_handle_desc),
            checked = settings.showBandHandle,
            onCheckedChange = { checked ->
                SettingsRepository.update { it.copy(showBandHandle = checked) }
            },
        )
    }
}

@Composable
private fun SpotlightCard(settings: OverlaySettings, onDrawZone: () -> Unit) {
    SectionCard(title = stringResource(R.string.section_spotlight)) {
        Text(
            text = stringResource(R.string.zone_current, stringResource(settings.zoneShape.labelRes)),
            style = MaterialTheme.typography.bodyMedium,
        )

        Button(onClick = onDrawZone, modifier = Modifier.fillMaxWidth()) {
            MaterialIcon(
                painter = painterResource(R.drawable.ic_edit),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.zone_draw_button))
        }

        OutlinedButton(
            onClick = {
                SettingsRepository.update {
                    it.copy(
                        zoneShape = ZoneShape.RECTANGLE,
                        zoneRect = NormRect.DEFAULT,
                        zonePath = emptyList(),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.zone_reset_button))
        }

        SwitchRow(
            title = stringResource(R.string.zone_button_switch),
            description = stringResource(R.string.zone_button_switch_desc),
            checked = settings.showZoneButton,
            onCheckedChange = { checked ->
                SettingsRepository.update { it.copy(showZoneButton = checked) }
            },
        )

        Text(
            text = stringResource(R.string.zone_tip),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DimCard() {
    SectionCard(title = stringResource(R.string.section_dim)) {
        Text(
            text = stringResource(R.string.dim_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreviewCard(settings: OverlaySettings, appliedOpacity: Float) {
    val lines = listOf(
        R.string.preview_line_1,
        R.string.preview_line_2,
        R.string.preview_line_3,
        R.string.preview_line_4,
        R.string.preview_line_5,
    )
    val shape = RoundedCornerShape(12.dp)

    SectionCard(title = stringResource(R.string.section_preview)) {
        // Fundal fix, deschis la culoare, ca să se vadă clar efectul filtrului.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(shape)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                lines.forEach { res ->
                    Text(
                        text = stringResource(res),
                        color = Color(0xFF1B1B1F),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            // Același View folosit de serviciu, deci previzualizarea este identică.
            AndroidView(
                factory = { ctx -> PrivacyOverlayView(ctx) },
                modifier = Modifier.matchParentSize(),
                update = { view ->
                    view.setSettings(settings)
                    view.alpha = appliedOpacity
                },
            )
        }
    }
}

@Composable
private fun QuickSettingsCard() {
    val context = LocalContext.current
    SectionCard(title = stringResource(R.string.section_tile)) {
        Text(
            text = stringResource(R.string.tile_desc),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            FilledTonalButton(onClick = { requestAddTile(context) }) {
                Text(stringResource(R.string.tile_add_button))
            }
        }
        Text(
            text = stringResource(R.string.tile_manual),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Componente reutilizabile
// ---------------------------------------------------------------------------

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Glisor cu etichetă. În timpul tragerii, setarea se actualizează doar în memorie
 * (filtrul se schimbă live); la eliberare se salvează o singură dată pe disc.
 */
@Composable
private fun LabeledSlider(
    label: String?,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    steps: Int = 0,
    startLabel: String? = null,
    endLabel: String? = null,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            onValueChangeFinished = { SettingsRepository.persist() },
        )
        if (startLabel != null && endLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = startLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = endLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Acțiuni de sistem
// ---------------------------------------------------------------------------

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun openOverlayPermissionSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        "package:${context.packageName}".toUri(),
    )
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        // Unele ROM-uri nu acceptă URI-ul cu pachet; deschidem lista generală.
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun requestAddTile(context: Context) {
    val statusBarManager = context.getSystemService(StatusBarManager::class.java) ?: return
    statusBarManager.requestAddTileService(
        ComponentName(context, PrivacyTileService::class.java),
        context.getString(R.string.tile_label),
        Icon.createWithResource(context, R.drawable.ic_shield),
        ContextCompat.getMainExecutor(context),
    ) { result ->
        val message = when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.tile_added
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.tile_already_added
            else -> R.string.tile_not_added
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
