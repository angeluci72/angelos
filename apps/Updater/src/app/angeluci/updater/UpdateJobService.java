package app.angeluci.updater;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

/**
 * Trabajo diario de JobScheduler. Solo corre con wifi (red sin coste), cargando y con el móvil
 * en reposo: así no gasta datos ni batería y no corta una llamada de WhatsApp al instalar.
 *
 * Para probarlo sin esperar: adb shell cmd jobscheduler run -f app.angeluci.updater 1
 */
public class UpdateJobService extends JobService {
    static final String TAG = "AngelOSUpdater";
    private static final int JOB_ID = 1;
    private static final long DAY_MS = 24 * 60 * 60 * 1000L;

    private Thread mWorker;

    static void schedule(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(JOB_ID) != null) {
            return;
        }
        JobInfo job = new JobInfo.Builder(JOB_ID,
                new ComponentName(context, UpdateJobService.class))
                .setPeriodic(DAY_MS)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresCharging(true)
                .setRequiresDeviceIdle(true)
                .setPersisted(true)
                .build();
        int result = js.schedule(job);
        Log.i(TAG, "Revisión diaria programada: " + (result == JobScheduler.RESULT_SUCCESS));
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        mWorker = new Thread(() -> {
            try {
                new WhatsAppUpdater(this).run();
            } catch (Exception e) {
                Log.e(TAG, "Fallo al buscar actualizaciones", e);
            } finally {
                jobFinished(params, false);
            }
        }, "AngelOSUpdater");
        mWorker.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // El sistema lo para si se pierden las condiciones (p. ej., se desconecta el wifi).
        if (mWorker != null) {
            mWorker.interrupt();
        }
        return true;
    }
}
