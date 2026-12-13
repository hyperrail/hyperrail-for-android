/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

package be.hyperrail.android.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.RemoteViews;

import be.hyperrail.android.R;
import be.hyperrail.android.activities.searchresult.LiveboardActivity;
import be.hyperrail.android.logging.HyperRailLog;
import be.hyperrail.opentransportdata.OpenTransportApi;
import be.hyperrail.opentransportdata.common.contracts.TransportStopsDataSource;
import be.hyperrail.opentransportdata.common.exceptions.StopLocationNotResolvedException;
import be.hyperrail.opentransportdata.common.models.StopLocation;

import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID;


public class NextDeparturesWidgetProvider extends AppWidgetProvider {
    private static final HyperRailLog log = HyperRailLog.getLogger(NextDeparturesWidgetProvider.class);
    private static final String ACTION_REFRESH = "be.hyperrail.android.widget.action.REFRESH";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_REFRESH.equals(intent.getAction())) {
            int appWidgetId = intent.getIntExtra(EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                AppWidgetManager.getInstance(context)
                        .notifyAppWidgetViewDataChanged(appWidgetId, android.R.id.list);
            }
            return;
        }
        super.onReceive(context, intent);
    }

    private static SharedPreferences getSharedPreferences(Context context) {
        return context.getSharedPreferences("widgets", Context.MODE_PRIVATE);
    }

    private static String stationKey(int appWidgetId) {
        return "NextDepartures:" + appWidgetId;
    }

    public static void configure(Context context, int appWidgetId, StopLocation station) {
        getSharedPreferences(context).edit()
                .putString(stationKey(appWidgetId), station.getSemanticId()).apply();
        updateAppWidgetData(context, AppWidgetManager.getInstance(context), appWidgetId, station);
    }

    static StopLocation getConfiguredStation(Context context, int appWidgetId)
            throws StopLocationNotResolvedException {
        String id = getSharedPreferences(context).getString(stationKey(appWidgetId), null);
        if (id == null) {
            return null;
        }

        TransportStopsDataSource stations = OpenTransportApi.getStopLocationProviderInstance();
        try {
            StopLocation station = stations.getStoplocationBySemanticId(id);
            if (station != null) {
                return station;
            }
        } catch (StopLocationNotResolvedException e) {
            // Older widgets can have a Hafas ID stored in their preferences.
        }
        return stations.getStoplocationByHafasId(id);
    }

    private void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        try {
            StopLocation station = getConfiguredStation(context, appWidgetId);
            if (station != null) {
                updateAppWidgetData(context, appWidgetManager, appWidgetId, station);
                appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, android.R.id.list);
            }
        } catch (StopLocationNotResolvedException | RuntimeException e) {
            log.warning("Could not update departure widget " + appWidgetId, e);
            appWidgetManager.updateAppWidget(appWidgetId,
                    new RemoteViews(context.getPackageName(), R.layout.widget_nextdepartures_error));
        }
    }

    private static void updateAppWidgetData(Context context, AppWidgetManager appWidgetManager,
                                            int appWidgetId, StopLocation station) {
        RemoteViews remoteViews = new RemoteViews(context.getPackageName(),
                R.layout.widget_nextdepartures);
        remoteViews.setTextViewText(R.id.text_station, station.getLocalizedName());

        Intent serviceIntent = new Intent(context, NextDeparturesWidgetService.class);
        serviceIntent.putExtra(EXTRA_APPWIDGET_ID, appWidgetId);
        // The adapter uses intent identity to distinguish widgets and ignores extras.
        serviceIntent.setData(Uri.parse(serviceIntent.toUri(Intent.URI_INTENT_SCHEME)));
        remoteViews.setRemoteAdapter(android.R.id.list, serviceIntent);
        remoteViews.setEmptyView(android.R.id.list, R.id.placeholder_no_data);
        Intent boardIntent = LiveboardActivity.createShortcutIntent(context, station.getHafasId());
        boardIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        remoteViews.setOnClickPendingIntent(R.id.text_station, PendingIntent.getActivity(
                context, appWidgetId, boardIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        remoteViews.setPendingIntentTemplate(android.R.id.list, PendingIntent.getActivity(
                context, appWidgetId, boardIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));

        Intent refreshIntent = new Intent(context, NextDeparturesWidgetProvider.class)
                .setAction(ACTION_REFRESH)
                .putExtra(EXTRA_APPWIDGET_ID, appWidgetId);
        remoteViews.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(
                context, appWidgetId, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        appWidgetManager.updateAppWidget(appWidgetId, remoteViews);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        SharedPreferences.Editor editor = getSharedPreferences(context).edit();
        for (int appWidgetId : appWidgetIds) {
            editor.remove(stationKey(appWidgetId));
        }
        editor.apply();
    }

    @Override
    public void onRestored(Context context, int[] oldWidgetIds, int[] newWidgetIds) {
        SharedPreferences prefs = getSharedPreferences(context);
        SharedPreferences.Editor editor = prefs.edit();
        for (int oldWidgetId : oldWidgetIds) {
            editor.remove(stationKey(oldWidgetId));
        }
        for (int i = 0; i < oldWidgetIds.length; i++) {
            editor.putString(stationKey(newWidgetIds[i]), prefs.getString(stationKey(oldWidgetIds[i]), null));
        }
        editor.apply();
    }
}
