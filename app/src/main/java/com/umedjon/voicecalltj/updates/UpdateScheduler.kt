package com.umedjon.voicecalltj.updates

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

object UpdateScheduler {
    private const val JOB_ID = 291

    fun schedule(context: Context) {
        val app = context.applicationContext
        val scheduler = app.getSystemService(JobScheduler::class.java)
        if (scheduler != null && scheduler.getPendingJob(JOB_ID) == null) {
            val job = JobInfo.Builder(JOB_ID, ComponentName(app, UpdateJobService::class.java))
                .setPeriodic(6L * 60L * 60L * 1000L)
                .build()
            runCatching { scheduler.schedule(job) }
        }
        Updates.enqueueIfDue(app)
    }
}

class UpdateJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        Updates.enqueueIfDue(applicationContext)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        Updates.initialize(applicationContext)
        val state = Updates.check(applicationContext, manual = false)
        return if (state is UpdateState.Failed) Result.retry() else Result.success()
    }
}
