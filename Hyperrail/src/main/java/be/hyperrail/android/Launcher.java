/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

package be.hyperrail.android;

import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.google.firebase.FirebaseApp;
import com.google.firebase.crashlytics.FirebaseCrashlytics;

import be.hyperrail.android.logging.HyperRailCrashlyticsLogWriter;
import be.hyperrail.android.logging.HyperRailLog;
import be.hyperrail.android.util.CrashlyticsOptInDialog;
import be.hyperrail.android.util.ReviewDialog;
import be.hyperrail.opentransportdata.OpenTransportApi;
import be.hyperrail.opentransportdata.be.IrailDataProvider;

public class Launcher extends android.app.Application {
    private final HyperRailCrashlyticsLogWriter logger = new HyperRailCrashlyticsLogWriter();
    private final SharedPreferences.OnSharedPreferenceChangeListener reportingListener = (preferences, key) -> {
        if (CrashlyticsOptInDialog.PREF_ENABLED.equals(key)
                || CrashlyticsOptInDialog.PREF_REPLIED.equals(key)) {
            updateCrashReporting(preferences);
        }
    };
    private FirebaseCrashlytics crashlytics;

    @Override
    public void onCreate() {
        super.onCreate();
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(this);
        if (!preferences.getBoolean(CrashlyticsOptInDialog.PREF_REPLIED, false)) {
            preferences.edit().putBoolean(CrashlyticsOptInDialog.PREF_ENABLED, false).apply();
        }
        preferences.registerOnSharedPreferenceChangeListener(reportingListener);
        updateCrashReporting(preferences);
        HyperRailLog.initLogWriter(logger);
        OpenTransportApi.init(getApplicationContext(), new IrailDataProvider(), logger);
        ReviewDialog.init(this);
    }

    private void updateCrashReporting(SharedPreferences preferences) {
        boolean enabled = preferences.getBoolean(CrashlyticsOptInDialog.PREF_REPLIED, false)
                && preferences.getBoolean(CrashlyticsOptInDialog.PREF_ENABLED, false);
        if (enabled && crashlytics == null && FirebaseApp.initializeApp(this) != null) {
            crashlytics = FirebaseCrashlytics.getInstance();
        }
        logger.setCrashlytics(enabled ? crashlytics : null);
        if (crashlytics != null) {
            crashlytics.setCrashlyticsCollectionEnabled(enabled);
        }
    }
}
