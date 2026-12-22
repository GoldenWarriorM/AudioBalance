package gwm.audiobalance.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.graphics.shapes.RoundedPolygon
import gwm.audiobalance.R
import gwm.audiobalance.audio.DeviceCategory
import gwm.audiobalance.data.SavedProfile
import gwm.audiobalance.system.AccessMode
import gwm.audiobalance.system.UiState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun BalanceScreen(
    state: UiState,
    tonePlaying: Boolean,
    onBalanceChange: (Int) -> Unit,
    onBalanceChangeFinished: () -> Unit,
    onNudge: (Int) -> Unit,
    onCenter: () -> Unit,
    onPerDeviceChange: (Boolean) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onRetryAccess: () -> Unit,
    onDismissError: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onToggleTone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val background = Brush.verticalGradient(
        listOf(colors.surfaceContainerLow, colors.background, colors.background),
    )
    var showAccessInfo by remember { mutableStateOf(false) }
    val blurRadius by animateFloatAsState(
        targetValue = if (showAccessInfo) 7f else 0f,
        animationSpec = tween(durationMillis = 240),
        label = "accessBlur",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .blur(blurRadius.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            Header(state.accessMode, onAccessClick = { showAccessInfo = true })
            Spacer(Modifier.height(18.dp))
            DeviceLine(state)
            Spacer(Modifier.height(16.dp))
            BalanceCard(
                percent = state.currentPercent,
                onBalanceChange = onBalanceChange,
                onBalanceChangeFinished = onBalanceChangeFinished,
                onNudge = onNudge,
                onCenter = onCenter,
            )
            Spacer(Modifier.height(14.dp))
            ToggleRow(
                tonePlaying = tonePlaying,
                perDevice = state.perDevice,
                onToggleTone = onToggleTone,
                onPerDeviceChange = onPerDeviceChange,
            )
            if (!state.bluetoothPermission) {
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onRequestBluetoothPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_allow_bt),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            AnimatedVisibility(
                visible = state.perDevice,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                ProfilesList(
                    profiles = state.profiles,
                    activeKey = state.activeDevice?.key,
                    onDeleteProfile = onDeleteProfile,
                )
            }
            if (state.lastError != null || state.accessMode == AccessMode.NONE) {
                Spacer(Modifier.height(14.dp))
                AccessCard(
                    state = state,
                    onRetryAccess = onRetryAccess,
                    onDismissError = onDismissError,
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(28.dp))
        }
    }

    if (showAccessInfo) {
        AccessInfoDialog(
            accessMode = state.accessMode,
            onDismiss = { showAccessInfo = false },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------------------------

@Composable
private fun Header(accessMode: AccessMode?, onAccessClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(MaterialShapes.Cookie9Sided.toShape(15))
                .background(Brush.linearGradient(listOf(colors.primary, colors.secondary))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = colors.surface,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.app_name),
            modifier = Modifier.weight(1f),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(8.dp))
        AccessPill(accessMode, onClick = onAccessClick)
    }
}

@Composable
private fun AccessPill(accessMode: AccessMode?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (label, tint) = when (accessMode) {
        AccessMode.DIRECT -> stringResource(R.string.access_system) to colors.primary
        AccessMode.ROOT -> stringResource(R.string.access_root) to colors.tertiary
        AccessMode.NONE -> stringResource(R.string.access_none) to colors.error
        null -> stringResource(R.string.access_checking) to colors.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(tint),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun AccessInfoDialog(
    accessMode: AccessMode?,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "accessDialogEnter",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = enter.coerceIn(0f, 1f)
                    scaleX = 0.94f + 0.06f * enter
                    scaleY = 0.94f + 0.06f * enter
                }
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 28.dp)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onDismiss() })
                },
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures { }
                    },
                shape = RoundedCornerShape(36.dp),
                color = colors.surfaceContainer.copy(alpha = 0.96f),
                border = BorderStroke(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.06f),
                            colors.primary.copy(alpha = 0.20f),
                        ),
                    ),
                ),
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.access_info_title),
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp),
                            fontSize = 26.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface,
                        )
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colors.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.access_info_intro),
                        modifier = Modifier.padding(horizontal = 6.dp),
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    AccessModeInfoRow(
                        title = stringResource(R.string.mode_root_title),
                        description = stringResource(R.string.mode_root_desc),
                        icon = Icons.Rounded.VerifiedUser,
                        tint = colors.tertiary,
                        active = accessMode == AccessMode.ROOT,
                    )
                    Spacer(Modifier.height(10.dp))
                    AccessModeInfoRow(
                        title = stringResource(R.string.mode_system_title),
                        description = stringResource(R.string.mode_system_desc),
                        icon = Icons.Rounded.Settings,
                        tint = colors.primary,
                        active = accessMode == AccessMode.DIRECT,
                    )
                    Spacer(Modifier.height(10.dp))
                    AccessModeInfoRow(
                        title = stringResource(R.string.mode_none_title),
                        description = stringResource(R.string.mode_none_desc),
                        icon = Icons.Rounded.Lock,
                        tint = colors.error,
                        active = accessMode == AccessMode.NONE,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = CircleShape,
                    ) {
                        Text(
                            text = stringResource(R.string.action_got_it),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccessModeInfoRow(
    title: String,
    description: String,
    icon: ImageVector,
    tint: Color,
    active: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = if (active) tint.copy(alpha = 0.16f) else colors.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    if (active) tint.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.22f),
                    Color.White.copy(alpha = 0.04f),
                ),
            ),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(42.dp)
                    .clip(MaterialShapes.Cookie9Sided.toShape(12))
                    .background(tint.copy(alpha = if (active) 0.28f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) tint else colors.onSurface,
                    )
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = description,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Active output
// ---------------------------------------------------------------------------------------------

@Composable
private fun DeviceLine(state: UiState) {
    val colors = MaterialTheme.colorScheme
    val device = state.activeDevice
    val category = device?.category ?: DeviceCategory.OTHER
    val tint = categoryTint(category)

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(categoryShape(category).toShape(0))
                .background(tint.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = device?.name ?: stringResource(R.string.no_active_output),
                fontSize = 18.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (device != null) {
                Text(
                    text = device.detail,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Balance card
// ---------------------------------------------------------------------------------------------

@Composable
private fun BalanceCard(
    percent: Int,
    onBalanceChange: (Int) -> Unit,
    onBalanceChangeFinished: () -> Unit,
    onNudge: (Int) -> Unit,
    onCenter: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val balanceDescription = stringResource(R.string.cd_balance, percent)
    // The hero value uses the same primary -> secondary gradient as the slider, and the visible
    // part of that gradient slides with the balance: fully blue at -100%, blue -> mint at center,
    // fully mint at +100%.
    val shift by animateFloatAsState(
        targetValue = (percent / 100f).coerceIn(-1f, 1f),
        animationSpec = tween(durationMillis = 180),
        label = "valueShift",
    )
    val valueStart = lerp(colors.primary, colors.secondary, if (shift > 0f) shift else 0f)
    val valueEnd = lerp(colors.primary, colors.secondary, if (shift < 0f) 1f + shift else 1f)
    val valueBrush = Brush.horizontalGradient(listOf(valueStart, valueEnd))

    val cardShape = RoundedCornerShape(36.dp)
    Surface(
        shape = cardShape,
        color = colors.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Fixed-height hero slot: the value text changes width, the layout never moves.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp)
                    .semantics { contentDescription = balanceDescription },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatShortPercent(percent),
                    style = LocalTextStyle.current.copy(
                        fontFeatureSettings = "tnum",
                        brush = valueBrush,
                    ),
                    fontSize = 56.sp,
                    lineHeight = 62.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Unspecified,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            val trackGradient = Brush.horizontalGradient(
                colors = listOf(colors.primary, colors.secondary),
            )
            val thumbGradient = Brush.verticalGradient(
                colors = listOf(colors.primary, colors.secondary),
            )
            Slider(
                value = percent.toFloat(),
                onValueChange = { onBalanceChange(it.roundToInt()) },
                onValueChangeFinished = onBalanceChangeFinished,
                valueRange = -100f..100f,
                thumb = {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(thumbGradient),
                    )
                },
                track = { sliderState ->
                    val range = sliderState.valueRange
                    val fraction = if (range.endInclusive > range.start) {
                        ((sliderState.value - range.start) / (range.endInclusive - range.start))
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp),
                    ) {
                        val stroke = size.height
                        val y = size.height / 2f
                        val startX = stroke / 2f
                        val endX = size.width - stroke / 2f
                        drawLine(
                            color = colors.surfaceContainerHighest,
                            start = Offset(startX, y),
                            end = Offset(endX, y),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                        val activeEnd = (size.width * fraction).coerceIn(startX, size.width)
                        if (fraction > 0.001f && activeEnd > startX) {
                            // Rounded left tip, flat right end tucked under the thumb pill so
                            // the cap never pokes out to the right of it.
                            drawLine(
                                brush = trackGradient,
                                start = Offset(startX, y),
                                end = Offset(activeEnd, y),
                                strokeWidth = stroke,
                                cap = StrokeCap.Butt,
                            )
                            drawCircle(
                                brush = trackGradient,
                                radius = stroke / 2f,
                                center = Offset(startX, y),
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = balanceDescription },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    stringResource(R.string.channel_left_short),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                )
                Text("0", fontSize = 12.sp, color = colors.onSurfaceVariant)
                Text(
                    stringResource(R.string.channel_right_short),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.secondary,
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ChannelBar(
                    label = stringResource(R.string.channel_left_short),
                    gainPercent = leftGainPercent(percent),
                    tint = colors.primary,
                    modifier = Modifier.weight(1f),
                )
                ChannelBar(
                    label = stringResource(R.string.channel_right_short),
                    gainPercent = rightGainPercent(percent),
                    tint = colors.secondary,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(18.dp))
            NudgeBar(
                percent = percent,
                onNudge = onNudge,
                onCenter = onCenter,
            )
        }
    }
}

@Composable
private fun ChannelBar(
    label: String,
    gainPercent: Int,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // Channel gain drives how energetic the wave is: a louder channel oscillates with a larger
    // amplitude and at a higher speed, a quieter channel calms down but keeps gently moving.
    val energy by animateFloatAsState(
        targetValue = (gainPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "channelGain",
    )
    val amplitude = 0.25f + 0.75f * energy
    val wavelength = (30f - 10f * energy).dp
    val waveSpeed = (6f + 38f * energy).dp
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "$gainPercent%",
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(2.dp))
        LinearWavyProgressIndicator(
            progress = { 1f },
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
            color = tint,
            trackColor = Color.Transparent,
            amplitude = { amplitude },
            wavelength = wavelength,
            waveSpeed = waveSpeed,
        )
    }
}

@Composable
private fun NudgeBar(
    percent: Int,
    onNudge: (Int) -> Unit,
    onCenter: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val buttonColors = ToggleButtonDefaults.tonalToggleButtonColors(
        containerColor = colors.surfaceContainerHighest,
        contentColor = colors.onSurface,
        checkedContainerColor = colors.primary,
        checkedContentColor = colors.onPrimary,
    )
    val shapes = ToggleButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        NudgeButton(
            label = "−10",
            checked = false,
            onClick = { onNudge(-10) },
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            colors = buttonColors,
            modifier = Modifier.weight(1f),
        )
        NudgeButton(
            label = "−1",
            checked = false,
            onClick = { onNudge(-1) },
            shapes = shapes,
            colors = buttonColors,
            modifier = Modifier.weight(1f),
        )
        NudgeButton(
            label = stringResource(R.string.action_center),
            checked = percent == 0,
            onClick = onCenter,
            shapes = shapes,
            colors = buttonColors,
            modifier = Modifier.weight(1.3f),
        )
        NudgeButton(
            label = "+1",
            checked = false,
            onClick = { onNudge(1) },
            shapes = shapes,
            colors = buttonColors,
            modifier = Modifier.weight(1f),
        )
        NudgeButton(
            label = "+10",
            checked = false,
            onClick = { onNudge(10) },
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            colors = buttonColors,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun NudgeButton(
    label: String,
    checked: Boolean,
    onClick: () -> Unit,
    shapes: androidx.compose.material3.ToggleButtonShapes,
    colors: androidx.compose.material3.ToggleButtonColors,
    modifier: Modifier = Modifier,
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        modifier = modifier.height(56.dp),
        shapes = shapes,
        colors = colors,
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Tone + profiles toggles
// ---------------------------------------------------------------------------------------------

@Composable
private fun ToggleRow(
    tonePlaying: Boolean,
    perDevice: Boolean,
    onToggleTone: () -> Unit,
    onPerDeviceChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shapes = ToggleButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight)
    val toneColors = ToggleButtonDefaults.tonalToggleButtonColors(
        containerColor = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        checkedContainerColor = colors.secondary,
        checkedContentColor = colors.onSecondary,
    )
    val profileColors = ToggleButtonDefaults.tonalToggleButtonColors(
        containerColor = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        checkedContainerColor = colors.primaryContainer,
        checkedContentColor = colors.onPrimaryContainer,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ToggleButton(
            checked = tonePlaying,
            onCheckedChange = { onToggleTone() },
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
            shapes = shapes,
            colors = toneColors,
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = if (tonePlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(
                    if (tonePlaying) R.string.tone_cd_stop else R.string.tone_cd_play,
                ),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(if (tonePlaying) R.string.tone_stop else R.string.tone_title),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            if (tonePlaying) {
                Spacer(Modifier.width(8.dp))
                PlayingBars(colors.onSecondary)
            }
        }
        ToggleButton(
            checked = perDevice,
            onCheckedChange = onPerDeviceChange,
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
            shapes = shapes,
            colors = profileColors,
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Devices,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.profiles_toggle),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun PlayingBars(tint: Color) {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        phase.animateTo(
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        )
    }
    val p = phase.value
    val heights = listOf(
        0.30f + 0.70f * abs(sin(p * PI + 0.2).toFloat()),
        0.30f + 0.70f * abs(sin(p * PI + 2.1).toFloat()),
        0.30f + 0.70f * abs(sin(p * PI + 4.0).toFloat()),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(18.dp),
    ) {
        heights.forEach { value ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((4f + 12f * value).dp)
                    .clip(RoundedCornerShape(50))
                    .background(tint),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Profiles
// ---------------------------------------------------------------------------------------------

@Composable
private fun ProfilesList(
    profiles: List<SavedProfile>,
    activeKey: String?,
    onDeleteProfile: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (profiles.isEmpty()) {
            Text(
                text = stringResource(R.string.profiles_empty),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            profiles.forEach { profile ->
                ProfileRow(
                    profile = profile,
                    active = profile.key == activeKey,
                    onDelete = { onDeleteProfile(profile.key) },
                )
            }
        }
    }
}

@Composable
private fun ProfileRow(
    profile: SavedProfile,
    active: Boolean,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (active) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = categoryIcon(profile.category),
                contentDescription = null,
                tint = if (active) colors.onPrimaryContainer else categoryTint(profile.category),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = profile.name,
                modifier = Modifier.weight(1f),
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (active) colors.onPrimaryContainer else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            // Fixed-width column so the device name never shifts when the value changes width.
            Text(
                text = formatShortPercent(profile.percent),
                modifier = Modifier.width(64.dp),
                style = LocalTextStyle.current.copy(
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.End,
                ),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    active -> colors.onPrimaryContainer
                    profile.percent == 0 -> colors.onSurfaceVariant
                    else -> colors.primary
                },
                maxLines = 1,
                softWrap = false,
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_profile, profile.name),
                    tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Access card
// ---------------------------------------------------------------------------------------------

@Composable
private fun AccessCard(
    state: UiState,
    onRetryAccess: () -> Unit,
    onDismissError: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val needsAccess = state.accessMode == AccessMode.NONE

    Surface(
        shape = RoundedCornerShape(30.dp),
        color = if (needsAccess) colors.errorContainer.copy(alpha = 0.42f) else colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (needsAccess) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = if (needsAccess) colors.error else colors.tertiary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(
                        if (needsAccess) R.string.access_root_needed_title else R.string.access_checking_title,
                    ),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (needsAccess) R.string.access_root_needed_desc else R.string.access_checking_desc,
                ),
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurfaceVariant,
            )

            if (state.lastError != null) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(17.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = state.lastError,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = colors.error,
                    )
                    TextButton(
                        onClick = onDismissError,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp),
                    ) {
                        Text(
                            stringResource(R.string.action_hide),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onRetryAccess,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_request_root),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------------------------

private fun curve(x: Float): Float {
    val clamped = x.coerceIn(0f, 1f)
    return (clamped * (clamped + 0.2f)) / 1.2f
}

/** Left channel gain in percent for a master balance in [-100, 100]. */
private fun leftGainPercent(balancePercent: Int): Int {
    val b = balancePercent.coerceIn(-100, 100) / 100f
    return if (b > 0f) (curve(1f - b) * 100f).roundToInt() else 100
}

/** Right channel gain in percent for a master balance in [-100, 100]. */
private fun rightGainPercent(balancePercent: Int): Int {
    val b = balancePercent.coerceIn(-100, 100) / 100f
    return if (b < 0f) (curve(1f + b) * 100f).roundToInt() else 100
}

@Composable
private fun formatShortPercent(percent: Int): String = when {
    percent > 0 -> stringResource(R.string.short_percent_right, percent)
    percent < 0 -> stringResource(R.string.short_percent_left, abs(percent))
    else -> stringResource(R.string.short_percent_zero)
}

private fun categoryIcon(category: DeviceCategory): ImageVector = when (category) {
    DeviceCategory.BLUETOOTH -> Icons.Rounded.BluetoothAudio
    DeviceCategory.WIRED -> Icons.Rounded.Headphones
    DeviceCategory.USB -> Icons.Rounded.Usb
    DeviceCategory.SPEAKER -> Icons.Rounded.Speaker
    DeviceCategory.OTHER -> Icons.Rounded.SurroundSound
}

private fun categoryShape(category: DeviceCategory): RoundedPolygon = when (category) {
    DeviceCategory.BLUETOOTH -> MaterialShapes.Cookie4Sided
    DeviceCategory.WIRED -> MaterialShapes.Sunny
    DeviceCategory.USB -> MaterialShapes.Diamond
    DeviceCategory.SPEAKER -> MaterialShapes.Clover4Leaf
    DeviceCategory.OTHER -> MaterialShapes.Circle
}

@Composable
private fun categoryTint(category: DeviceCategory): Color {
    val colors = MaterialTheme.colorScheme
    return when (category) {
        DeviceCategory.BLUETOOTH -> colors.primary
        DeviceCategory.WIRED -> colors.secondary
        DeviceCategory.USB -> colors.tertiary
        DeviceCategory.SPEAKER -> colors.primary
        DeviceCategory.OTHER -> colors.onSurfaceVariant
    }
}
