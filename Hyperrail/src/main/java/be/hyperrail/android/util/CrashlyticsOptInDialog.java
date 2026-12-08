/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

package be.hyperrail.android.util;

import android.app.AlertDialog;
import android.content.Context;
import android.preference.PreferenceManager;

import be.hyperrail.android.R;

public final class CrashlyticsOptInDialog {
    public static final String PREF_REPLIED = "crashreporting_optin_replied";
    public static final String PREF_ENABLED = "pref_crashlytics_enabled";

    private CrashlyticsOptInDialog() {}

    public static void showDialogOnce(Context context) {
        if (PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_REPLIED, false)) {
            return;
        }
        new AlertDialog.Builder(context)
                .setTitle(R.string.crashlytics_dialog_title)
                .setMessage(R.string.crashlytics_dialog_message)
                .setPositiveButton(R.string.crashlytics_dialog_button_enable,
                        (dialog, which) -> setChoice(context, true))
                .setNegativeButton(R.string.crashlytics_dialog_button_disable,
                        (dialog, which) -> setChoice(context, false))
                .show();
    }

    public static void setChoice(Context context, boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_REPLIED, true)
                .putBoolean(PREF_ENABLED, enabled)
                .apply();
    }
}
