package com.alfred.wearbridge.data.environment

import android.content.Context
import com.alfred.wearbridge.core.ModuleStatus
import com.alfred.wearbridge.core.contract.PackageNames
import com.alfred.wearbridge.core.dnd.DndController
import com.alfred.wearbridge.core.dnd.DndPolicyEngine
import com.alfred.wearbridge.data.shell.SystemGateway

/** Readiness check items displayed on the Setup Wizard and System screen. */
enum class CheckItem(
    val title: String,
    val summary: String,
    val required: Boolean,
    val needsRoot: Boolean = false,
) {
    ROOT("Root permissions", "Used to grant permissions, add battery whitelist, open watch firmware updates", true),
    MODULE("LSPosed module", "Enable this module in LSPosed and check the watch plug-in scope, then restart the phone", true),
    PLUGIN("Galaxy Wearable watch plug-in", "Requires Galaxy Wearable installed and connected watch", true),
    DND_PLUGIN("Watch plug-in · Do not disturb permission", "Main link: Switch directly within the plug-in process without disturbing it, and will not be affected by background freezing", false, needsRoot = true),
    DND_APP("This app · Do not disturb permission", "Backup link: When the plug-in does not have permission, this application will switch to Do Not Disturb.", false),
    BATTERY_PLUGIN("Watch plug-in · battery whitelist", "Prevents the system from freezing the plug-in in the background and delaying sync", false, needsRoot = true),
    BATTERY_APP("This application · Battery optimization whitelist", "Get backup links and event records delivered in a timely manner", false),
}

/** Snapshot of all 7 environment readiness checks plus detected runtime metadata. */
data class CheckReport(
    val results: Map<CheckItem, Boolean> = emptyMap(),
    val pluginPackage: String = PackageNames.PLUGIN,
    val pluginVersion: String? = null,
    val moduleApi: Int = 0,
    val dndFilter: Int = DndPolicyEngine.FILTER_UNKNOWN,
) {
    operator fun get(item: CheckItem): Boolean? = results[item]

    val isChecked: Boolean
        get() = results.isNotEmpty()

    /** At least one DND path (plugin primary or app fallback) is granted. */
    val dndOk: Boolean
        get() = results[CheckItem.DND_PLUGIN] == true || results[CheckItem.DND_APP] == true

    /** All required prerequisites plus at least one DND path pass. */
    val requiredOk: Boolean
        get() = CheckItem.entries.filter { it.required }.all { results[it] == true } && dndOk

    val allOk: Boolean
        get() = results.size == CheckItem.entries.size && results.values.all { it }

    val readyCount: Int
        get() = results.values.count { it }

    val totalCount: Int
        get() = CheckItem.entries.size
}

/** Collects environment readiness checks using a single batched Root query. */
class EnvironmentRepository(
    private val context: Context,
    private val gateway: SystemGateway,
) {
    /** Blocking; call from an IO dispatcher. */
    fun collect(): CheckReport {
        val pluginPkg = gateway.activePluginPackage()
        val rootChecks = gateway.collectBatchedRootChecks()
        val version = gateway.pluginVersion()
        val results = linkedMapOf(
            CheckItem.ROOT to rootChecks.rootGranted,
            CheckItem.MODULE to ModuleStatus.isActive(),
            CheckItem.PLUGIN to (version != null),
            CheckItem.DND_PLUGIN to rootChecks.pluginHasDndAccess,
            CheckItem.DND_APP to DndController.hasAccess(context),
            CheckItem.BATTERY_PLUGIN to rootChecks.pluginInDozeWhitelist,
            CheckItem.BATTERY_APP to gateway.isIgnoringBatteryOptimizations(),
        )
        return CheckReport(
            results = results,
            pluginPackage = pluginPkg,
            pluginVersion = version,
            moduleApi = ModuleStatus.apiVersion(),
            dndFilter = DndController.currentFilter(context),
        )
    }
}
