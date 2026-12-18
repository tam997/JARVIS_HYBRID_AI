package vn.jarvis.aiengine

import android.app.ActivityManager
import android.content.Context
import android.net.*
import android.os.*
import vn.jarvis.core.*

data class Health(val online:Boolean, val available:Long, val ram:Long, val thermal:Int, val battery:Int, val saver:Boolean) {
    fun fits(bytes:Long) = bytes>0 && available > bytes + (768L shl 20)
    fun tune(c:Config, bytes:Long): Config {
        check(fits(bytes)) { "Thiếu RAM trống. Hãy dùng GGUF nhỏ hơn." }
        check(thermal < PowerManager.THERMAL_STATUS_CRITICAL) { "Máy quá nóng. Hãy để máy nguội." }
        val slow = saver || battery in 0..15 || thermal >= PowerManager.THERMAL_STATUS_MODERATE
        val limit = when {
            available-bytes < (1536L shl 20) -> 1024
            available-bytes < (3L shl 30) || slow -> 2048
            else -> 8192
        }
        return c.copy(window=minOf(c.window,limit), threads=minOf(c.threads, if (slow) 2 else Runtime.getRuntime().availableProcessors()))
    }
}
fun Context.health():Health {
    val cm = getSystemService(ConnectivityManager::class.java)
    val pm = getSystemService(PowerManager::class.java)
    val mem = ActivityManager.MemoryInfo()
    getSystemService(ActivityManager::class.java).getMemoryInfo(mem)
    return Health(cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)==true,
        mem.availMem,mem.totalMem,pm.currentThermalStatus,getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),pm.isPowerSaveMode)
}

enum class Route { LOCAL, ASK, BLOCK }
fun route(mode: Mode, q:String, h:Health, bytes:Long):Route {
    if(mode==Mode.OFFLINE) return Route.LOCAL
    if(mode==Mode.ONLINE) return if(h.online) Route.ASK else Route.BLOCK
    if(!h.online) return Route.LOCAL
    val complex = q.length > 450 || Regex("phân tích|lập trình|so sánh|thiết kế|debug|analyze|分析",RegexOption.IGNORE_CASE).containsMatchIn(q)
    return if(complex || !h.fits(bytes) || h.thermal>=3 || h.battery in 0..10) Route.ASK else Route.LOCAL
}
