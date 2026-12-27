package com.family.tutor

import android.Manifest
import android.app.*
import android.app.job.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import kotlinx.coroutines.*

private const val CHANNEL = "study_summary"
private const val JOB = 502
private fun Context.alertPrefs() = getSharedPreferences(CHANNEL,Context.MODE_PRIVATE)
private fun Context.permitted() = (Build.VERSION.SDK_INT < 33 ||
    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
    getSystemService(NotificationManager::class.java).areNotificationsEnabled()

@Composable
fun ReportAlerts() {
    val ctx=LocalContext.current
    val prefs=ctx.alertPrefs()
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled",false)) }
    var error by remember { mutableStateOf("") }
    fun toggle(on: Boolean) {
        val scheduler=ctx.getSystemService(JobScheduler::class.java)
        error=""
        if (!on) scheduler.cancel(JOB) else {
            if (!ctx.permitted()) { error="通知未开启，仍可在家长模式查看。";return }
            val task=JobInfo.Builder(JOB,ComponentName(ctx,ReportJob::class.java))
                .setPeriodic(6*60*60*1000L).setPersisted(true).build()
            if (scheduler.schedule(task)!=JobScheduler.RESULT_SUCCESS) { error="请稍后重试";return }
        }
        prefs.edit().putBoolean("enabled",on).apply()
        enabled=on
    }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { toggle(true) }
    Btn(if(enabled) "关闭本机周报、月报提醒" else "开启本机周报、月报提醒",false) {
        if(!enabled && Build.VERSION.SDK_INT>=33 && !ctx.permitted()) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        else toggle(!enabled)
    }
    if(error.isNotEmpty()) Text(error,color=CWarn)
}

class ReportJob : JobService() {
    private var work: Job?=null
    override fun onStartJob(params: JobParameters): Boolean {
        work=CoroutineScope(Dispatchers.Main).launch {
            var retry=false
            try {
                val prefs=alertPrefs()
                if(prefs.getBoolean("enabled",false) && permitted()){
                    App.init(applicationContext)
                    val mgr=getSystemService(NotificationManager::class.java)
                    mgr.createNotificationChannel(NotificationChannel(CHANNEL,"学习报告",NotificationManager.IMPORTANCE_DEFAULT))
                    val records=history()
                    val today=LocalDate.now()
                    for(cycle in Cycle.entries){
                        val report=withContext(Dispatchers.Default){ records.report(cycle,today,1) }
                        val end=report.range.end.toString()
                        if(!report.hasData || prefs.getString(cycle.name,null)==end || App.dao.setting("read_$cycle")==end) continue
                        val tap=PendingIntent.getActivity(this@ReportJob,0,Intent(this@ReportJob,MainActivity::class.java)
                            .putExtra("report",true),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                        val notification=Notification.Builder(this@ReportJob,CHANNEL)
                            .setContentTitle("学习${cycle.title}已更新").setContentText("进入家长模式查看")
                            .setSmallIcon(R.drawable.skill_book).setVisibility(Notification.VISIBILITY_PRIVATE)
                            .setAutoCancel(true).setContentIntent(tap).build()
                        if(permitted() && prefs.getBoolean("enabled",false)) {
                            mgr.notify(JOB+cycle.ordinal,notification)
                            prefs.edit().putString(cycle.name,end).apply()
                        }
                    }
                }
            } catch(e: CancellationException){ throw e } catch(_:Exception) { retry=true }
            jobFinished(params,retry)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { work?.cancel();return true }
}
