package io.rfsj.adiraiprayer;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Periodic OS-persisted watchdog that re-arms prayer alarms if the phone cleared or missed them. */
public class J extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        M.watchdog(this, true);
        return false;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return false;
    }
}
