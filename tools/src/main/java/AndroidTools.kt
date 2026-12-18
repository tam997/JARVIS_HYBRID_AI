package vn.jarvis.tools

import android.content.*
import android.net.Uri
import android.media.AudioManager
import android.provider.*
import android.app.*
import android.Manifest
import android.content.pm.PackageManager
import java.time.*
import vn.jarvis.agent.*

fun Context.apps():List<Pair<String,String>> =
    packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
        .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }.distinct().sortedBy { it.first }

fun Context.agenda():String {
    check(checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED) { "Chưa cấp quyền đọc lịch" }
    val start=LocalDate.now().atStartOfDay(ZoneId.systemDefault())
    val fields=arrayOf(CalendarContract.Instances.BEGIN,CalendarContract.Instances.TITLE)
    return CalendarContract.Instances.query(contentResolver,fields,start.toInstant().toEpochMilli(),start.plusDays(1).toInstant().toEpochMilli()).use { cursor ->
        buildList {
            while(cursor!=null && cursor.moveToNext() && size<50) {
                val time=Instant.ofEpochMilli(cursor.getLong(0)).atZone(start.zone).toLocalTime()
                add("$time • ${cursor.getString(1)}")
            }
        }.joinToString("\n").ifBlank { "Lịch trống" }
    }
}
fun Context.settingsIntent()=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))

fun Activity.dispatch(call:Call):String {
    check(!getSystemService(KeyguardManager::class.java).isDeviceLocked)
    call.validate()
    val a=call.arg
    val q=Uri.encode(a)
    fun view(url:String)=Intent(Intent.ACTION_VIEW,Uri.parse(url))
    val intent=when(call.tool) {
        Tool.APP -> {
            val matches=apps().filter { it.first.equals(a,true) || it.second==a }
            require(matches.size==1) { "Chọn đúng tên gói trong danh sách ứng dụng" }
            checkNotNull(packageManager.getLaunchIntentForPackage(matches.single().second))
        }
        Tool.YOUTUBE -> {
            val url="https://www.youtube.com/results?search_query=$q"
            val yt=view(url).setPackage("com.google.android.youtube")
            if(yt.resolveActivity(packageManager)!=null) yt else view(url)
        }
        Tool.MAP -> view("geo:0,0?q=$q")
        Tool.WEB -> view(a)
        Tool.SEARCH -> view("https://www.google.com/search?q=$q")
        Tool.WEATHER -> view("https://www.google.com/search?q=weather+$q")
        Tool.EMAIL -> Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:?body=$q")).putExtra(Intent.EXTRA_TEXT,a)
        Tool.MESSAGE -> Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:")).putExtra("sms_body",a)
        Tool.EVENT -> Intent(Intent.ACTION_INSERT,CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE,a)
        Tool.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        Tool.ALARM -> Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,a.substringBefore(":").toInt())
            .putExtra(AlarmClock.EXTRA_MINUTES,a.substringAfter(":").toInt()).putExtra(AlarmClock.EXTRA_SKIP_UI,false)
        Tool.TIMER -> Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,a.toInt()*60).putExtra(AlarmClock.EXTRA_SKIP_UI,false)
        Tool.VOLUME -> {
            val audio=getSystemService(AudioManager::class.java)
            val stream=AudioManager.STREAM_MUSIC
            val max=audio.getStreamMaxVolume(stream)
            audio.setStreamVolume(stream,max*a.toInt()/100,AudioManager.FLAG_SHOW_UI)
            return "Âm lượng • ${audio.getStreamVolume(stream)}/$max"
        }
        Tool.CALC -> return "$a = ${calculate(a)}"
        else -> error("Cần bộ xử lý nội bộ")
    }
    try { startActivity(intent) }
    catch (_:ActivityNotFoundException) { error("Không có ứng dụng xử lý trên thiết bị") }
    return "Đã chuyển yêu cầu sang ứng dụng. Kiểm tra kết quả ở đó."
}
