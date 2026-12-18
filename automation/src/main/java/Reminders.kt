package vn.jarvis.automation

import android.content.Context
import android.app.*
import androidx.work.*
import vn.jarvis.database.Journal

fun Context.notifyUser(id:Long, text:String) {
    val mgr=getSystemService(NotificationManager::class.java)
    check(mgr.areNotificationsEnabled()) { "Chưa bật thông báo" }
    mgr.createNotificationChannel(NotificationChannel("remind","Nhắc việc",NotificationManager.IMPORTANCE_DEFAULT))
    check(mgr.getNotificationChannel("remind").importance!=NotificationManager.IMPORTANCE_NONE)
    mgr.notify(id.toInt(),Notification.Builder(this,"remind")
        .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("JARVIS").setContentText(text)
        .setStyle(Notification.BigTextStyle().bigText(text.take(2000)))
        .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true).build())
}
class ReminderWorker(ctx:Context,params:WorkerParameters):CoroutineWorker(ctx,params) {
    override suspend fun doWork():Result {
        val j=Journal(applicationContext)
        val e=j.dao.find(inputData.getLong("id",0)) ?: return Result.failure()
        return try {
            check(e.kind=="reminder")
            check(applicationContext.getSharedPreferences("jarvis",0).getBoolean("allow.REMIND",true))
            applicationContext.notifyUser(e.id,j.decode(e).body)
            j.dao.delete(e.id)
            j.log("Đã nhắc việc")
            Result.success()
        } catch (_:IllegalStateException) {j.log("Không gửi được nhắc việc"); Result.failure()}
    }
}
