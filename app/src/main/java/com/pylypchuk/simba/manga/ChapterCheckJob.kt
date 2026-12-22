package com.pylypchuk.simba.manga

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class ChapterCheckJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var check: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        // Будильник працює — запасній задачі нема чого робити
        if (params.jobId == PERIODIC && !ChapterSchedule.overdue()) return false
        check = scope.launch {
            try {
                withContext(Dispatchers.IO) { ChapterSchedule.check() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("ChapterCheckJob", "Chapter check failed", e)
            } finally {
                if (isActive) jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        check?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val PERIODIC = 4201
        private const val NOW = 4204
        private val PERIOD = TimeUnit.HOURS.toMillis(3)

        private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)!!

        private fun job(context: Context, id: Int) =
            JobInfo.Builder(id, ComponentName(context, ChapterCheckJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)

        /** Запасна задача на випадок, якщо будильник не спрацював. Вже заплановану не чіпаємо: відлік почався б заново. */
        fun plan(context: Context): Boolean {
            val scheduler = scheduler(context)
            if (scheduler.getPendingJob(PERIODIC)?.intervalMillis == PERIOD) return true
            val job = job(context, PERIODIC).setPeriodic(PERIOD, TimeUnit.HOURS.toMillis(1)).setPersisted(true).build()
            return scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS
        }

        /** Перевірка одразу, щойно є мережа. Термінова задача працює і тоді, коли телефон спить. */
        fun now(context: Context) {
            val scheduler = scheduler(context)
            if (Build.VERSION.SDK_INT >= 31 &&
                scheduler.schedule(job(context, NOW).setExpedited(true).build()) == JobScheduler.RESULT_SUCCESS
            ) return
            // Ліміт термінових вичерпано або Android старіший за 12
            scheduler.schedule(job(context, NOW).build())
        }

        fun cancel(context: Context) {
            scheduler(context).cancel(PERIODIC)
            scheduler(context).cancel(NOW)
        }
    }
}
