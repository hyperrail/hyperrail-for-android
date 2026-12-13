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

package be.hyperrail.android.activities;

import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.appcompat.widget.Toolbar;

import be.hyperrail.android.R;
import be.hyperrail.android.util.ActivityInsets;
import be.hyperrail.android.adapter.OnRecyclerItemClickListener;
import be.hyperrail.android.fragments.LiveboardSearchFragment;
import be.hyperrail.android.persistence.Suggestion;
import be.hyperrail.android.widget.NextDeparturesWidgetProvider;
import be.hyperrail.opentransportdata.common.requests.LiveboardRequest;

public class NextDeparturesWidgetConfiguration extends AppCompatActivity implements OnRecyclerItemClickListener<Suggestion<LiveboardRequest>> {

    private int appWidgetId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        appWidgetId = getIntent().getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        Intent result = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
        setResult(RESULT_CANCELED, result);
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }

        setContentView(R.layout.activity_station_picker);
        ActivityInsets.apply(this);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        setTitle(R.string.title_pick_station);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(false);
        }
        LiveboardSearchFragment frg = new LiveboardSearchFragment();
        frg.setAlternativeOnClickListener(this);
        getSupportFragmentManager().beginTransaction().replace(R.id.fragment_container, frg).commit();
    }

    @Override
    public void onRecyclerItemClick(RecyclerView.Adapter sender, Suggestion<LiveboardRequest> object) {
        NextDeparturesWidgetProvider.configure(this, appWidgetId, object.getData().getStation());
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId));
        finish();
    }
}
