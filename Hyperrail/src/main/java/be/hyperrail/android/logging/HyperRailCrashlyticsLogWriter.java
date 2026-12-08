package be.hyperrail.android.logging;

import com.google.firebase.crashlytics.FirebaseCrashlytics;

public class HyperRailCrashlyticsLogWriter extends HyperRailConsoleLogWriter {
    private volatile FirebaseCrashlytics crashlytics;

    public void setCrashlytics(FirebaseCrashlytics crashlytics) {
        this.crashlytics = crashlytics;
    }

    @Override
    public void logException(String tag, Throwable throwable) {
        super.logException(tag, throwable);
        FirebaseCrashlytics reporter = crashlytics;
        if (reporter != null) {
            // Exception messages, causes and custom log values can contain travel queries.
            RuntimeException report = new RuntimeException(throwable.getClass().getName());
            report.setStackTrace(throwable.getStackTrace());
            reporter.recordException(report);
        }
    }
}
