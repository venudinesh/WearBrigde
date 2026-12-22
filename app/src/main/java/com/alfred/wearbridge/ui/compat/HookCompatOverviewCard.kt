package com.alfred.wearbridge.ui.compat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alfred.wearbridge.core.compat.HookAvailabilityState
import com.alfred.wearbridge.core.compat.ScanFallbackReason
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.data.compat.HookCompatUiState
import com.alfred.wearbridge.data.compat.PackageCompatUiSummary
import com.alfred.wearbridge.data.compat.TargetPackageLabels
import com.alfred.wearbridge.presentation.AppUiAction
import com.alfred.wearbridge.ui.components.ActionChip
import com.alfred.wearbridge.ui.components.CardDivider
import com.alfred.wearbridge.ui.components.MicroBadge
import com.alfred.wearbridge.ui.components.SectionHeader
import com.alfred.wearbridge.ui.components.StatusPill
import com.alfred.wearbridge.ui.components.SurfaceCard
import com.alfred.wearbridge.ui.theme.WearBridgeTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Copy
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Share

/**
 * Multi-version APK compatibility matrix card displaying per-APK scan status, LSPosed scope
 * coverage, dex-stripped reflection mode notice, and 1-tap rescan/diagnostic export controls.
 */
@Composable
fun HookCompatOverviewCard(
    compat: HookCompatUiState,
    isModuleActive: Boolean,
    onAction: (AppUiAction) -> Unit,
    onInspectPackage: (String) -> Unit,
    modifier: Modifier = Modifier,
    installedOnly: Boolean = false,
    title: String = "Target application compatibility scan",
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    val orderedPackages = PackageNames.ALL_HOOK_SCOPES.map { pkg ->
        compat.packages[pkg] ?: PackageCompatUiSummary(
            packageName = pkg,
            displayName = TargetPackageLabels.displayName(pkg),
            installed = false,
        )
    }.let { list ->
        if (installedOnly) {
            list.filter { it.installed }
        } else {
            list.sortedByDescending { it.installed }
        }
    }

    val (badgeText, badgeFg, badgeBg) = when {
        compat.isScanningAny -> Triple("Scanning…", colors.primary, colors.primaryContainer)
        compat.totalRuntimeFailedUnits > 0 -> Triple(
            "${compat.totalRuntimeFailedUnits} abnormal circuit breaker",
            colors.danger,
            colors.dangerContainer,
        )
        compat.totalAutoDisabledUnits > 0 -> Triple(
            "${compat.totalAutoDisabledUnits} items have been automatically disabled",
            colors.danger,
            colors.dangerContainer,
        )
        compat.totalDegradedUnits > 0 -> Triple(
            "${compat.totalDegradedUnits} downgrades",
            colors.warning,
            colors.warningContainer,
        )
        compat.installedPackageCount > 0 -> Triple("All compatible", colors.primary, colors.primaryContainer)
        else -> Triple("To be tested", colors.inkTertiary, colors.well)
    }

    val subtitle = if (compat.installedPackageCount > 0) {
        "${compat.installedPackageCount}/${PackageNames.ALL_HOOK_SCOPES.size} scoped apps have been detected, click to view details and diagnosis"
    } else {
        "Automatically scan target APK symbol compatibility, missing or abnormal Hooks will be automatically disabled to avoid host crashes"
    }

    Column(modifier = modifier) {
        SectionHeader(
            title = title,
            subtitle = subtitle,
            badgeText = badgeText,
            badgeContentColor = badgeFg,
            badgeContainerColor = badgeBg,
        )
        Spacer(Modifier.height(4.dp))
        SurfaceCard {
            if (orderedPackages.isEmpty()) {
                Text(
                    text = "The installed target application has not been detected yet. After installation, the compatibility information will be automatically scanned and cached.",
                    style = type.cardSummary,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                orderedPackages.forEachIndexed { idx, pkg ->
                    if (idx > 0) CardDivider()
                    PackageCompatRow(
                        pkg = pkg,
                        isModuleActive = isModuleActive,
                        onRequestScope = { onAction(AppUiAction.RequestLspScope(pkg.packageName)) },
                        onClick = { onInspectPackage(pkg.packageName) },
                    )
                }
            }

            CardDivider()
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ActionChip(
                    text = if (compat.isScanningAny) "Scanning…" else "Rescan all",
                    icon = MiuixIcons.Refresh,
                    prominent = true,
                    enabled = !compat.isScanningAny,
                    accentColor = colors.primary,
                    onClick = { onAction(AppUiAction.ScanAllCompat(force = true)) },
                )
                if (!installedOnly) {
                    ActionChip(
                        text = "Export diagnostic report",
                        icon = MiuixIcons.Share,
                        accentColor = colors.inkSecondary,
                        onClick = { onAction(AppUiAction.ExportCompatDiagnostics(null)) },
                    )
                    ActionChip(
                        text = "Copy summary",
                        icon = MiuixIcons.Copy,
                        accentColor = colors.inkSecondary,
                        onClick = { onAction(AppUiAction.CopyCompatDiagnosticsSummary(null)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PackageCompatRow(
    pkg: PackageCompatUiSummary,
    isModuleActive: Boolean,
    onRequestScope: () -> Unit,
    onClick: () -> Unit,
) {
    val colors = WearBridgeTheme.colors
    val type = WearBridgeTheme.typography

    val (pillText, pillFg, pillBg, pillDot) = compatStatePillColors(pkg)
    val versionLine = when {
        !pkg.installed -> "Not installed"
        pkg.versionName != null && pkg.longVersionCode != null ->
            "v${pkg.versionName} (${pkg.longVersionCode})" +
                if (pkg.splitCount > 0) " / ${pkg.splitCount} splits" else ""
        pkg.versionName != null -> "v${pkg.versionName}"
        else -> "Installed"
    }
    val modeNote = when (pkg.scanFallbackReason) {
        ScanFallbackReason.DEX_STRIPPED_APK -> "Runtime reflection verification (system pre-compiled APK)"
        ScanFallbackReason.APK_UNREADABLE -> "The APK is restricted and cannot be read directly, and has been returned to reflection verification."
        ScanFallbackReason.DEXKIT_INIT_ERROR -> "Static engine exception, reflection verification has been returned"
        null -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = pkg.installed, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pkg.displayName,
                    style = type.cardTitle,
                    color = if (pkg.installed) colors.inkPrimary else colors.inkTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = versionLine,
                    style = type.monoMeta,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (modeNote != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = modeNote,
                        style = type.caption,
                        color = colors.inkTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (pkg.isScanning) {
                InfiniteProgressIndicator(modifier = Modifier.size(18.dp))
            } else {
                StatusPill(
                    text = pillText,
                    contentColor = pillFg,
                    containerColor = pillBg,
                    dotColor = pillDot,
                )
            }

            if (pkg.installed) {
                Icon(
                    imageVector = MiuixIcons.ChevronForward,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = colors.inkTertiary,
                )
            }
        }

        if (pkg.installed && pkg.inLspScope == false) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MicroBadge(
                    text = "LSPosed scope unchecked",
                    contentColor = colors.warning,
                    containerColor = colors.warningContainer,
                )
                if (isModuleActive) {
                    ActionChip(
                        text = "request scope",
                        accentColor = colors.warning,
                        onClick = onRequestScope,
                    )
                }
            }
        }
    }
}

@Composable
internal fun compatStatePillColors(
    pkg: PackageCompatUiSummary,
): CompatPillStyle {
    val colors = WearBridgeTheme.colors
    return when {
        !pkg.installed -> CompatPillStyle("Not installed", colors.inkTertiary, colors.well, null)
        pkg.isScanning -> CompatPillStyle("Scanning", colors.primary, colors.primaryContainer, null)
        pkg.runtimeFailedCount > 0 -> CompatPillStyle(
            "${pkg.runtimeFailedCount} circuit breakers",
            colors.danger,
            colors.dangerContainer,
            colors.danger,
        )
        pkg.incompatibleCount > 0 -> CompatPillStyle(
            "${pkg.incompatibleCount} disabled",
            colors.danger,
            colors.dangerContainer,
            colors.danger,
        )
        pkg.degradedCount > 0 -> CompatPillStyle(
            "${pkg.degradedCount} downgrades",
            colors.warning,
            colors.warningContainer,
            colors.warning,
        )
        pkg.scannedAtMs > 0L -> CompatPillStyle(
            "Compatible",
            colors.primary,
            colors.primaryContainer,
            colors.primary,
        )
        else -> CompatPillStyle("To be scanned", colors.inkSecondary, colors.well, null)
    }
}

internal data class CompatPillStyle(
    val label: String,
    val fg: Color,
    val bg: Color,
    val dot: Color?,
)

@Composable
internal fun unitStatePillStyle(state: HookAvailabilityState): CompatPillStyle {
    val colors = WearBridgeTheme.colors
    return when (state) {
        HookAvailabilityState.AVAILABLE -> CompatPillStyle("Compatible", colors.primary, colors.primaryContainer, colors.primary)
        HookAvailabilityState.DEGRADED -> CompatPillStyle("partial downgrade", colors.warning, colors.warningContainer, colors.warning)
        HookAvailabilityState.INCOMPATIBLE_STATIC -> CompatPillStyle("Automatically disabled", colors.danger, colors.dangerContainer, colors.danger)
        HookAvailabilityState.RUNTIME_FAILED -> CompatPillStyle("Abnormal fuse", colors.danger, colors.dangerContainer, colors.danger)
        HookAvailabilityState.USER_DISABLED -> CompatPillStyle("Closed", colors.inkTertiary, colors.well, null)
        HookAvailabilityState.PENDING_SCAN -> CompatPillStyle("To be scanned", colors.inkSecondary, colors.well, null)
        HookAvailabilityState.NOT_INSTALLED -> CompatPillStyle("Not installed", colors.inkTertiary, colors.well, null)
    }
}
