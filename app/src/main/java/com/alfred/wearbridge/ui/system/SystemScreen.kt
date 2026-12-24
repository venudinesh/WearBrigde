package com.alfred.wearbridge.ui.system

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.presentation.AppUiState
import com.alfred.wearbridge.ui.components.BridgeActionRow
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.IconBadge
import com.alfred.wearbridge.ui.components.PageContainer
import com.alfred.wearbridge.ui.components.ScopeInfoSheet
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.components.WearBridgeIcons
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import com.alfred.wearbridge.ui.theme.WearBridgeTokens
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward

/** Secondary console pages under the System & Guardian ("System and Guardian") tab. */
enum class SystemModule(val title: String) {
    ENVIRONMENT("Environment and adaptation range"),
    KEEP_ALIVE("Process keep-alive and anti-freeze"),
    WATCH_TELEMETRY("Watch telemetry and system integration"),
    WIFI_SYNC("Wi-Fi password synchronization"),
    APPEARANCE("Appearance and themes"),
    ABOUT_UPDATE("About and updates"),
}

/**
 * System & Guardian ("System and Guardian") screen:
 * - Level 1 (`activeModule == null`): balanced 2-column console cards, aligned watch integration
 *   & Root Wi-Fi sync card, 4-mode theme swatch picker, and About/Update card.
 * - Level 2 (`activeModule != null`): deep consoles (`ENVIRONMENT`, `KEEP_ALIVE`, `WATCH_TELEMETRY`).
 */
@Composable
fun SystemScreen(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onInspectCompatPackage: (String) -> Unit = {},
    activeModule: SystemModule? = null,
    onOpenModule: (SystemModule) -> Unit = {},
) {
    var showScopeSheet by remember { mutableStateOf(false) }

    LaunchedEffect(activeModule, state.isRootGranted) {
        if ((activeModule == null || activeModule == SystemModule.KEEP_ALIVE) &&
            state.isRootGranted &&
            !state.keepAlive.hasChecked &&
            !state.keepAlive.isLoading
        ) {
            onAction(AppUiAction.RefreshKeepAliveStatus)
        }
    }

    AnimatedContent(
        targetState = activeModule,
        transitionSpec = {
            if (targetState != null && initialState == null) {
                (slideInHorizontally(initialOffsetX = { it / 5 }) + fadeIn()) togetherWith
                    (slideOutHorizontally(targetOffsetX = { -it / 10 }) + fadeOut())
            } else if (targetState == null && initialState != null) {
                (slideInHorizontally(initialOffsetX = { -it / 10 }) + fadeIn()) togetherWith
                    (slideOutHorizontally(targetOffsetX = { it / 5 }) + fadeOut())
            } else {
                fadeIn() togetherWith fadeOut()
            }
        },
        label = "system_module_nav",
    ) { module ->
        if (module == null) {
            SystemHomeFlow(
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onAction = onAction,
                onOpenModule = onOpenModule,
                onOpenReleaseNotes = onOpenReleaseNotes,
                onOpenScopeSheet = { showScopeSheet = true },
            )
        } else {
            SystemModuleDetailPage(
                module = module,
                state = state,
                contentPadding = contentPadding,
                scrollBehavior = scrollBehavior,
                onAction = onAction,
                onOpenSetup = onOpenSetup,
                onOpenReleaseNotes = onOpenReleaseNotes,
                onInspectCompatPackage = onInspectCompatPackage,
                onOpenModule = onOpenModule,
                onOpenScopeSheet = { showScopeSheet = true },
            )
        }
    }

    ScopeInfoSheet(
        show = showScopeSheet,
        hookCompat = state.hookCompat,
        capabilities = state.deviceCapabilities,
        onCopyPackage = { label, pkg ->
            onAction(AppUiAction.CopyText(label, pkg))
        },
        onDismiss = { showScopeSheet = false },
    )
}

@Composable
private fun SystemHomeFlow(
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenModule: (SystemModule) -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onOpenScopeSheet: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography
    val report = state.environment.report
    val adaptation = state.adaptationState
    val compatFaults = state.visibleCompatIssueCount

    val envHasFault = compatFaults > 0 || (state.isChecked && !report.requiredOk)
    val envAccent = when {
        compatFaults > 0 -> colors.danger
        state.isChecked && !report.requiredOk -> colors.warning
        else -> colors.primary
    }
    val envContainer = when {
        compatFaults > 0 -> colors.dangerContainer
        state.isChecked && !report.requiredOk -> colors.warningContainer
        else -> colors.primaryContainer
    }
    val envSubtitle = when {
        compatFaults > 0 -> "$compatFaults adaptation or scope issues pending"
        !state.isChecked -> "Checking runtime environment…"
        !report.requiredOk -> "${report.readyCount}/${report.totalCount} passed; required items need fixing"
        adaptation != null && adaptation.totalCount > 0 ->
            "Adapted ${adaptation.readyCount}/${adaptation.totalCount} · Environment ${report.readyCount}/${report.totalCount}"
        else -> "${report.readyCount}/${report.totalCount} environment checks ready"
    }

    val ka = state.keepAlive
    val kaActive = state.isRootGranted && ka.config.enabled
    val kaHasWarning = !state.isRootGranted || ka.frozenCount > 0
    val kaAccent = when {
        kaHasWarning -> colors.warning
        kaActive -> colors.primary
        else -> colors.inkTertiary
    }
    val kaContainer = when {
        kaHasWarning -> colors.warningContainer
        kaActive -> colors.primaryContainer
        else -> colors.well
    }
    val kaSubtitle = when {
        !state.isRootGranted -> "Root access required"
        ka.frozenCount > 0 -> "${ka.frozenCount} managed processes frozen"
        kaActive && ka.totalCount > 0 -> "Guarding (${ka.runningCount}/${ka.totalCount} running)"
        kaActive -> "Background anti-kill guard enabled"
        else -> "Scheduled keep-alive not enabled"
    }

    val config = state.config
    val telemetry = state.watchTelemetry
    val telemetryLowBattery = telemetry.hasBatteryLevel && telemetry.batteryLevel <= 15 && !telemetry.isCharging
    val telemetryRightText = when {
        telemetry.isDisconnected -> "Bluetooth disconnected"
        telemetry.hasBatteryLevel && telemetry.isCharging -> "Charging ${telemetry.batteryLevel}%"
        telemetry.hasBatteryLevel -> "${telemetry.batteryLevel}%"
        config.watchBatteryTelemetry -> "Already turned on"
        else -> "Closed"
    }
    val telemetryRightColor = when {
        telemetry.isDisconnected || telemetryLowBattery -> colors.danger
        telemetry.hasBatteryLevel && telemetry.isPsm -> colors.warning
        else -> colors.inkSecondary
    }

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        isRefreshing = state.environment.isChecking,
        onRefresh = { onAction(AppUiAction.RefreshEnvironment) },
    ) {
        // Equal-height 2-column quick console cards
        item(key = "system_console_tiles") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickConsoleCard(
                    title = "Environment and adaptation",
                    subtitle = envSubtitle,
                    icon = WearBridgeIcons.HookShieldScan,
                    iconTint = envAccent,
                    iconContainer = envContainer,
                    subtitleAlert = envHasFault,
                    borderAlert = compatFaults > 0,
                    onClick = { onOpenModule(SystemModule.ENVIRONMENT) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
                QuickConsoleCard(
                    title = "Process keep-alive guard",
                    subtitle = kaSubtitle,
                    icon = WearBridgeIcons.ProcessGuard,
                    iconTint = kaAccent,
                    iconContainer = kaContainer,
                    subtitleAlert = ka.frozenCount > 0,
                    borderAlert = ka.frozenCount > 0,
                    onClick = { onOpenModule(SystemModule.KEEP_ALIVE) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }

        // Watch connection & system integration (aligned on single 16dp left axis)
        item(key = "group_watch_integration") {
            Column {
                SectionHeader(title = "Watch connection and system integration")
                Spacer(Modifier.height(WearBridgeTokens.SectionHeaderGap))
                SurfaceCard {
                    val telemetrySummary = when {
                        state.showDeviceCenterBridge -> "Battery focus notification, system Bluetooth battery and Smart Hub"
                        state.deviceCapabilities.profile.supportsHyperOsFocus -> "Battery focus notification, full-charge alert and system Bluetooth battery"
                        else -> "Real-time charging notification, full-charge alert and system Bluetooth battery"
                    }
                    BridgeActionRow(
                        title = "Watch telemetry and system integration",
                        summary = telemetrySummary,
                        summaryMaxLines = 1,
                        endActions = {
                            Text(
                                text = telemetryRightText,
                                style = type.label,
                                color = telemetryRightColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        onClick = { onOpenModule(SystemModule.WATCH_TELEMETRY) },
                    )
                    CardDivider()
                    WifiSyncInlineBlock(
                        state = state,
                        onAction = onAction,
                    )
                }
            }
        }

        // Inlined 4-mode Appearance & Theme swatch card
        item(key = "group_appearance_inline") {
            ThemePickerCard(
                selected = state.themeMode,
                onSelect = { mode -> onAction(AppUiAction.SetThemeMode(mode)) },
            )
        }

        // Inlined About & Update card
        item(key = "group_about_update_inline") {
            AboutUpdateCard(
                state = state,
                onAction = onAction,
                onOpenReleaseNotes = onOpenReleaseNotes,
                onOpenEnvironment = { onOpenModule(SystemModule.ENVIRONMENT) },
                onOpenScopeSheet = onOpenScopeSheet,
            )
        }
    }
}

@Composable
private fun QuickConsoleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconContainer: Color,
    subtitleAlert: Boolean,
    borderAlert: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    SurfaceCard(
        modifier = modifier,
        cornerRadius = WearBridgeTokens.TileRadius,
        borderColor = if (borderAlert) {
            iconTint.copy(alpha = if (colors.isDark) 0.36f else 0.28f)
        } else {
            Color.Transparent
        },
        contentPadding = PaddingValues(15.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconBadge(
                icon = icon,
                contentColor = iconTint,
                containerColor = iconContainer,
                size = 34.dp,
                iconSize = 18.dp,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = MiuixIcons.ChevronForward,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = colors.inkTertiary,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = type.tileTitle,
            color = colors.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = type.cardSummary,
            color = if (subtitleAlert) iconTint else colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SystemModuleDetailPage(
    module: SystemModule,
    state: AppUiState,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    onAction: (AppUiAction) -> Unit,
    onOpenSetup: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onInspectCompatPackage: (String) -> Unit,
    onOpenModule: (SystemModule) -> Unit,
    onOpenScopeSheet: () -> Unit,
) {
    val isRefreshing = when (module) {
        SystemModule.ENVIRONMENT -> state.environment.isChecking
        SystemModule.KEEP_ALIVE -> state.keepAlive.isLoading
        else -> false
    }
    val onRefresh: (() -> Unit)? = when (module) {
        SystemModule.ENVIRONMENT -> {
            { onAction(AppUiAction.RefreshEnvironment) }
        }

        SystemModule.KEEP_ALIVE -> if (state.isRootGranted) {
            { onAction(AppUiAction.RefreshKeepAliveStatus) }
        } else {
            null
        }

        else -> null
    }

    PageContainer(
        contentPadding = contentPadding,
        scrollBehavior = scrollBehavior,
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
    ) {
        item(key = "system_module_${module.name}") {
            when (module) {
                SystemModule.ENVIRONMENT -> EnvironmentToolsSection(
                    state = state,
                    onAction = onAction,
                    onOpenSetup = onOpenSetup,
                    onInspectCompatPackage = onInspectCompatPackage,
                )

                SystemModule.KEEP_ALIVE -> KeepAliveCard(
                    state = state,
                    onAction = onAction,
                )

                SystemModule.WATCH_TELEMETRY -> WatchTelemetryCard(
                    state = state,
                    onAction = onAction,
                )

                SystemModule.WIFI_SYNC -> WifiSyncCard(
                    state = state,
                    onAction = onAction,
                )

                SystemModule.APPEARANCE -> ThemePickerCard(
                    selected = state.themeMode,
                    onSelect = { mode -> onAction(AppUiAction.SetThemeMode(mode)) },
                )

                SystemModule.ABOUT_UPDATE -> AboutUpdateCard(
                    state = state,
                    onAction = onAction,
                    onOpenReleaseNotes = onOpenReleaseNotes,
                    onOpenEnvironment = { onOpenModule(SystemModule.ENVIRONMENT) },
                    onOpenScopeSheet = onOpenScopeSheet,
                )
            }
        }
    }
}
