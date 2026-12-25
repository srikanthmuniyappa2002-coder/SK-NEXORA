package com.sk.nexora;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class BackupJob extends JobService {
  @Override
  public boolean onStopJob(JobParameters jobParameters) {
    return true;
  }

  void runBackup(JobParameters jobParameters) {
    boolean z;
    Vault vault = new Vault(this);
    try {
      vault.runScheduled();
      z = false;
    } catch (Exception unused) {
      vault.pref.edit().putBoolean("backupError", true).apply();
      z = true;
    }
    jobFinished(jobParameters, z);
  }

  @Override
  public boolean onStartJob(final JobParameters jobParameters) {
    new Thread(
            new Runnable() {
              @Override
              public final void run() {
                BackupJob.this.runBackup(jobParameters);
              }
            })
        .start();
    return true;
  }
}
