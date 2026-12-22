package com.facet.band;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** The quiet periodic update check (Off / Daily / Weekly). It only records the result for the Updates page. */
public class UpdateJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            Updater.check(getApplicationContext());
            Updater.notifyIfNew(getApplicationContext());
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return true; }
}
