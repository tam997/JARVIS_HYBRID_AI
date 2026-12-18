package vn.jarvis.automation

import android.content.Context
import android.service.notification.*
import android.app.Notification
import vn.jarvis.database.*
import vn.jarvis.tools.agenda
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.*
import java.util.concurrent.TimeUnit
import org.json.JSONObject

enum class Trigger(val title:String) { ONCE("Một lần"), DAILY("Hằng ngày"), CHARGE("Khi đang sạc"), NOTICE("Thông báo") }
data class Rule(val trigger:Trigger,val at:String,val actions:String,val enabled:Boolean=true) {
    fun validate() {
        if(trigger==Trigger.NOTICE) require(at.matches(Regex("""[a-zA-Z][\w.]{2,150}"""))) { "Nhập tên gói Android" }
        else LocalTime.parse(at)
        require(actions.length<=1500 && actions.lines().size in 1..6)
        actions.lines().forEach {
            require(it=="lịch" || (it.startsWith("nhắc ") && it.drop(5).isNotBlank()) ||
                (it.startsWith("ghi ") && it.drop(4).isNotBlank())) { "Chỉ hỗ trợ nhắc, ghi hoặc lịch" }
        }
    }
    fun encode()=JSONObject().put("type",trigger.name).put("at",at).put("actions",actions).put("enabled",enabled).toString()
    fun delay(now:ZonedDateTime):Long {
        val target=now.toLocalDate().atTime(LocalTime.parse(at)).atZone(now.zone)
        return Duration.between(now,if(target>now) target else target.plusDays(1)).toMillis()
    }
    companion object {
        fun parse(body:String)=JSONObject(body).run {
            Rule(Trigger.valueOf(getString("type")),getString("at"),getString("actions"),getBoolean("enabled"))
        }
    }
}
private fun ruleName(id:Long)="automation-$id"
fun Context.scheduleRule(id:Long,rule:Rule) {
    val manager=WorkManager.getInstance(this)
    val name=ruleName(id)
    if(!rule.enabled || rule.trigger==Trigger.NOTICE) {manager.cancelUniqueWork(name);return}
    val data=workDataOf("id" to id)
    val wait=rule.delay(ZonedDateTime.now())
    if(rule.trigger==Trigger.DAILY) {
        val req=PeriodicWorkRequestBuilder<RuleWorker>(24,TimeUnit.HOURS).setInputData(data).setInitialDelay(wait,TimeUnit.MILLISECONDS).build()
        manager.enqueueUniquePeriodicWork(name,ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,req)
    } else {
        val req=OneTimeWorkRequestBuilder<RuleWorker>().setInputData(data).setInitialDelay(wait,TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiresCharging(rule.trigger==Trigger.CHARGE).build()).build()
        manager.enqueueUniqueWork(name,ExistingWorkPolicy.REPLACE,req)
    }
}
suspend fun Context.runRule(id:Long,rule:Rule) {
    rule.validate()
    val journal=Journal(this)
    val prefs=getSharedPreferences("jarvis",0)
    rule.actions.lines().forEachIndexed { i,step ->
        currentCoroutineContext().ensureActive()
        fun checkPermission(tool:String) {check(prefs.getBoolean("allow.$tool",true)) { "Tiện ích $tool đã tắt" }}
        when {
            step.startsWith("ghi ") -> { checkPermission("NOTE");journal.save("memo",step.drop(4)) }
            else -> {
                checkPermission("REMIND")
                val text=if(step=="lịch") {checkPermission("TODAY");agenda()} else step.drop(5)
                notifyUser(id*10+i,text)
            }
        }
        journal.log("Quy trình $id • bước ${i+1}")
    }
}
class RuleWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params) {
    override suspend fun doWork():Result {
        val j=Journal(applicationContext)
        val id=inputData.getLong("id",0)
        val item=j.dao.find(id) ?: return Result.failure()
        if(item.kind!="rule") return Result.failure()
        val rule=Rule.parse(j.decode(item).body)
        if(!rule.enabled || ((rule.trigger==Trigger.NOTICE)!=inputData.getBoolean("notice",false))) return Result.success()
        return try {
            applicationContext.runRule(id,rule)
            if(rule.trigger in listOf(Trigger.ONCE,Trigger.CHARGE) && j.dao.find(id)==item)
                j.save("rule",rule.copy(enabled=false).encode(),id)
            Result.success()
        } catch (e:CancellationException) {throw e}
        catch (_:Exception) {j.log("Quy trình $id • lỗi, kiểm tra quyền");Result.failure()}
    }
}
class Notices:NotificationListenerService() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    override fun onDestroy() {scope.cancel();super.onDestroy()}
    override fun onNotificationPosted(sbn:StatusBarNotification) {
        val pkg=sbn.packageName
        if(pkg==packageName || sbn.isOngoing) return
        val prefs=getSharedPreferences("jarvis",0)
        if(pkg!=prefs.getString("noticePackage","")) return
        val body=sbn.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.take(500).orEmpty()
        if(body.isBlank() || Regex("""(?i)otp|passcode|password|mật khẩu|xác minh|\d{4,}""").containsMatchIn(body)) return
        recent.value=(listOf(body)+recent.value).take(10)
        scope.launch {
            val journal=Journal(applicationContext)
            for (row in journal.dao.all("rule")) {
                val rule=Rule.parse(journal.decode(row).body)
                if(rule.enabled && rule.trigger==Trigger.NOTICE && rule.at==pkg) {
                    val req=OneTimeWorkRequestBuilder<RuleWorker>().setInputData(workDataOf("id" to row.id,"notice" to true)).build()
                    WorkManager.getInstance(applicationContext).enqueueUniqueWork(ruleName(row.id),ExistingWorkPolicy.KEEP,req)
                }
            }
        }
    }
    companion object { val recent=MutableStateFlow<List<String>>(emptyList()) }
}
