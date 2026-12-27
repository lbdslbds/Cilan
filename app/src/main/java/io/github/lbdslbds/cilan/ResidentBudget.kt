package io.github.lbdslbds.cilan

import android.app.MemoryBudgetManager
import android.content.Context

/** Android 17 QPR2+. The manifest remains the primary source of the budget. */
internal object ResidentBudget {
    private const val target = BuildConfig.RESIDENT_BUDGET_MIB * 1024L * 1024L
    private var checked = false

    // Called on the main thread once per process, never on the lookup path.
    fun ensureApplied(context: Context) {
        if (checked) return
        checked = true
        val manager = context.getSystemService(MemoryBudgetManager::class.java) ?: return
        try {
            if (manager.packageBudgetBytes != MemoryBudgetManager.LIMIT_IS_DISABLED) return
            manager.setPackageBudgetBytes(target)
            // Some systems expose only a process budget. Cilan has one app process.
            if (manager.packageBudgetBytes == MemoryBudgetManager.LIMIT_IS_DISABLED &&
                manager.processBudgetBytes == MemoryBudgetManager.LIMIT_IS_DISABLED) {
                manager.setProcessBudgetBytes(target)
            }
        } catch (_: UnsupportedOperationException) {
            // The memory controller is optional on some devices.
        } catch (_: IllegalArgumentException) {
            // Android 17 QPR2 rejects a request above an existing, tighter system ceiling.
        } catch (_: SecurityException) {
            // A restricted process can still use the dictionary.
        }
    }
}
