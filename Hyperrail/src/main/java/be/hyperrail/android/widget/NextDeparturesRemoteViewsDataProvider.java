/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/.
 */

package be.hyperrail.android.widget;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.joda.time.DateTime;
import org.joda.time.Duration;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import be.hyperrail.android.R;
import be.hyperrail.android.logging.HyperRailLog;
import be.hyperrail.opentransportdata.OpenTransportApi;
import be.hyperrail.opentransportdata.common.contracts.QueryTimeDefinition;
import be.hyperrail.opentransportdata.common.contracts.TransportDataErrorResponseListener;
import be.hyperrail.opentransportdata.common.contracts.TransportDataSource;
import be.hyperrail.opentransportdata.common.contracts.TransportDataSuccessResponseListener;
import be.hyperrail.opentransportdata.common.exceptions.StopLocationNotResolvedException;
import be.hyperrail.opentransportdata.common.models.Liveboard;
import be.hyperrail.opentransportdata.common.models.LiveboardType;
import be.hyperrail.opentransportdata.common.models.StopLocation;
import be.hyperrail.opentransportdata.common.models.VehicleStop;
import be.hyperrail.opentransportdata.common.requests.ExtendLiveboardRequest;
import be.hyperrail.opentransportdata.common.requests.LiveboardRequest;
import be.hyperrail.opentransportdata.common.requests.ResultExtensionType;
import be.hyperrail.opentransportdata.util.OccupancyHelper;

import static android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID;
import static android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID;

class NextDeparturesRemoteViewsDataProvider implements RemoteViewsService.RemoteViewsFactory {
    private static final HyperRailLog log = HyperRailLog.getLogger(NextDeparturesRemoteViewsDataProvider.class);
    private static final int MAX_DEPARTURES = 20;
    private static final int REFRESH_TIMEOUT_SECONDS = 20;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormat.forPattern("HH:mm");
    private final Context context;
    private final int appWidgetId;
    private volatile VehicleStop[] stops;

    public NextDeparturesRemoteViewsDataProvider(Context applicationContext, Intent intent) {
        context = applicationContext;
        appWidgetId = intent.getIntExtra(EXTRA_APPWIDGET_ID, INVALID_APPWIDGET_ID);
    }

    @Override
    public void onCreate() {
        // The service binds on the main thread. The host loads the data in onDataSetChanged().
    }

    @Override
    public synchronized void onDataSetChanged() {
        stops = loadDepartures();
    }

    private VehicleStop[] loadDepartures() {
        try {
            StopLocation station = NextDeparturesWidgetProvider.getConfiguredStation(context, appWidgetId);
            if (station == null) {
                return null;
            }
            LiveboardRequest request = new LiveboardRequest(station, QueryTimeDefinition.EQUAL_OR_LATER,
                    LiveboardType.DEPARTURES, null);
            CountDownLatch completed = new CountDownLatch(1);
            AtomicReference<Liveboard> result = new AtomicReference<>();
            TransportDataSource api = OpenTransportApi.getDataProviderInstance();
            TransportDataSuccessResponseListener<Liveboard> onSuccess = (data, tag) -> {
                result.set(data);
                completed.countDown();
            };
            TransportDataErrorResponseListener onError = (error, tag) -> {
                log.warning("Departure widget request failed", error);
                completed.countDown();
            };
            request.setCallback((data, tag) -> {
                if (data != null && data.getStops().length == 0) {
                    // The initial search window can be empty, especially overnight.
                    ExtendLiveboardRequest next = new ExtendLiveboardRequest(data, ResultExtensionType.APPEND);
                    next.setCallback(onSuccess, onError, null);
                    api.extendLiveboard(next);
                } else {
                    onSuccess.onSuccessResponse(data, tag);
                }
            }, onError, null);
            api.getLiveboard(request);
            if (!completed.await(REFRESH_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                log.warning("Departure widget request timed out");
                return null;
            }
            Liveboard liveboard = result.get();
            return liveboard == null ? null : liveboard.getStops();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (StopLocationNotResolvedException | RuntimeException e) {
            log.warning("Could not load departures for widget " + appWidgetId, e);
        }
        return null;
    }

    @Override
    public void onDestroy() {
    }

    @Override
    public int getCount() {
        return getCount(stops);
    }

    private int getCount(VehicleStop[] departures) {
        return departures == null || departures.length == 0 ? 1
                : Math.min(departures.length, MAX_DEPARTURES);
    }

    @Override
    public RemoteViews getViewAt(int position) {
        VehicleStop[] departures = stops;
        if (position < 0 || position >= getCount(departures)) {
            return null;
        }
        if (departures == null || departures.length == 0) {
            RemoteViews status = new RemoteViews(context.getPackageName(), R.layout.widget_nextdepartures_status);
            status.setTextViewText(R.id.widget_status, context.getString(departures == null
                    ? R.string.widget_load_failed : R.string.widget_no_departures));
            return status;
        }

        // Construct a remote views item based on the app widget item XML file,
        // and set the text based on the position.
        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.listview_liveboard_widget);
        VehicleStop stop = departures[position];
        bindTimeAndDelays(rv, stop);
        rv.setOnClickFillInIntent(R.id.binder, new Intent());
        rv.setTextViewText(R.id.text_destination, stop.getHeadsign());

        rv.setTextViewText(R.id.text_train_number, stop.getVehicle().getNumber());
        rv.setTextViewText(R.id.text_train_type, stop.getVehicle().getType());
        rv.setTextViewText(R.id.text_platform, stop.getPlatform());

        if (stop.isDepartureCanceled()) {
            rv.setTextViewText(R.id.text_platform, "X");

            rv.setTextViewText(R.id.text_train_status,
                    context.getString(R.string.status_cancelled));
            rv.setViewVisibility(R.id.layout_train_status_container, View.VISIBLE);
            rv.setViewVisibility(R.id.image_occupancy, View.GONE);
        } else {
            rv.setViewVisibility(R.id.layout_train_status_container, View.GONE);
            rv.setViewVisibility(R.id.image_occupancy, View.VISIBLE);
            rv.setImageViewResource(R.id.image_occupancy,
                    OccupancyHelper.getOccupancyDrawable(stop.getOccupancyLevel()));
        }

        return rv;
    }

    private void bindTimeAndDelays(RemoteViews rv, VehicleStop stop) {
        DateTime departure = stop.getDepartureTime();
        DateTime time = departure != null ? departure : stop.getArrivalTime();
        Duration delay = departure != null ? stop.getDepartureDelay() : stop.getArrivalDelay();
        boolean delayed = time != null && delay != null && delay.getStandardSeconds() > 0;
        rv.setTextViewText(R.id.text_time1, time == null ? "" : TIME_FORMAT.print(time));
        rv.setTextViewText(R.id.text_delay1, delayed
                ? context.getString(R.string.delay, delay.getStandardMinutes()) : "");
        rv.setTextViewText(R.id.text_delay_time, delayed ? TIME_FORMAT.print(time.plus(delay)) : "");
    }

    @Override
    public RemoteViews getLoadingView() {
        return null;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public boolean hasStableIds() {
        return false;
    }

}
