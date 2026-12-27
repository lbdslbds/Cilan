package io.github.lbdslbds.cilan

import android.app.Activity
import android.app.Application
import android.app.MemoryBudgetManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import org.json.JSONObject

/**
 * CI-only application. Measure the optimized UI with no debugger, network or instrumentation.
 * The manifest removes INTERNET. Only this variant includes the synthetic transport.
 */
class ReplayApplication : Application(), Application.ActivityLifecycleCallbacks {
    override fun onCreate() {
        super.onCreate()
        Access(this).save("benchmark-only", "english")
        registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityPreCreated(activity: Activity, state: Bundle?) {
        if (activity !is MainActivity) return
        activity.api = Collins { path, key ->
            check(key == "benchmark-only")
            check(path.startsWith("/english/search/first?q="))
            if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_2) {
                BudgetSample.record(this)
            }
            val term = path.substringAfter("?q=").substringBefore('&')
            require(term.matches(Regex("[a-z]{1,24}")))
            val count = if (term == "extended") 48 else 6
            val body = buildString {
                append("<div><h1>$term</h1><span class='pron'>/test/</span><audio>")
                for (region in listOf("gb","us")) {
                    append("<source src='https://api.collinsdictionary.com/media/en_$region/fixture.mp3'/>")
                }
                append("</audio><div><span class='pos'>noun</span></div>")
                repeat(count) { i ->
                    append("<div><span class='sensenum'>" + (i + 1) + ". </span>")
                    append("<span class='def'>Synthetic example for memory testing.</span>")
                    append("<div><span class='example'>内存测试用例 · $term</span></div></div>")
                }
                append("</div>")
            }
            JSONObject().put("entryId",term).put("entryLabel",term).put("entryContent",body).toString()
        }
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

// Isolate the minor-SDK class reference from the Android 16 execution path.
private object BudgetSample {
    fun record(app: Application) {
        val manager = app.getSystemService(MemoryBudgetManager::class.java) ?: return
        try {
            Log.i("CilanBudget","package=${manager.packageBudgetBytes} process=${manager.processBudgetBytes} " +
                "resident=${manager.packageCurrentUsageBytes}")
        } catch (_: UnsupportedOperationException) {
            Log.i("CilanBudget","Budget reporting unavailable")
        }
    }
}
