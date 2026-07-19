package com.modsim.android.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.modsim.android.R;
import com.modsim.android.core.Flowsheet;
import com.modsim.android.core.Stream;
import java.util.HashMap;
import java.util.Map;

public class ReportsFragment {

    private View view;
    private Flowsheet flowsheet;

    public ReportsFragment(View view, Flowsheet flowsheet) {
        this.view = view;
        this.flowsheet = flowsheet;
    }

    public void updateReports() {
        TextView tvStatus = view.findViewById(R.id.tv_reports_status);
        LinearLayout tableLayout = view.findViewById(R.id.reports_table_layout);
        PSDPlotView plotView = view.findViewById(R.id.psd_plot_view);

        if (flowsheet == null || flowsheet.getStreams().isEmpty()) {
            tvStatus.setVisibility(View.VISIBLE);
            tableLayout.setVisibility(View.GONE);
            plotView.setVisibility(View.GONE);
            return;
        }

        tvStatus.setVisibility(View.GONE);
        tableLayout.setVisibility(View.VISIBLE);
        plotView.setVisibility(View.VISIBLE);

        tableLayout.removeAllViews();
        Context context = view.getContext();

        // Build Table Header Row
        LinearLayout headerRow = new LinearLayout(context);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setBackgroundColor(Color.parseColor("#37474F"));
        headerRow.setPadding(8, 12, 8, 12);

        String[] headers = {
            context.getString(R.string.rep_stream_id),
            context.getString(R.string.rep_solid_flow),
            context.getString(R.string.rep_water_flow),
            context.getString(R.string.rep_percent_solids),
            context.getString(R.string.rep_solid_density)
        };

        for (String h : headers) {
            TextView tv = createCell(context, h, true, Color.WHITE);
            headerRow.addView(tv);
        }

        // Add size classes headers
        double[] sizes = Stream.SIZE_CLASSES;
        for (double size : sizes) {
            TextView tv = createCell(context, size + " mm", true, Color.WHITE);
            headerRow.addView(tv);
        }

        tableLayout.addView(headerRow);

        // Populate Stream Rows
        Map<String, double[]> plotData = new HashMap<>();

        // Add global feed stream
        addStreamRow(context, tableLayout, flowsheet.getFeedStream(), plotData);

        // Add other streams
        for (Stream stream : flowsheet.getStreams().values()) {
            addStreamRow(context, tableLayout, stream, plotData);
        }

        // Feed data to plot
        plotView.setStreamPsds(plotData);
    }

    private void addStreamRow(Context context, LinearLayout tableLayout, Stream s, Map<String, double[]> plotData) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(8, 8, 8, 8);

        // Alternate row colors
        if (tableLayout.getChildCount() % 2 == 1) {
            row.setBackgroundColor(Color.parseColor("#ECEFF1"));
        } else {
            row.setBackgroundColor(Color.WHITE);
        }

        row.addView(createCell(context, s.getId(), true, Color.BLACK));
        row.addView(createCell(context, String.format("%.2f", s.getSolidFlowRate()), false, Color.BLACK));
        row.addView(createCell(context, String.format("%.2f", s.getWaterFlowRate()), false, Color.BLACK));
        row.addView(createCell(context, String.format("%.1f%%", s.getPercentSolids()), false, Color.BLACK));
        row.addView(createCell(context, String.format("%.2f", s.getSolidDensity()), false, Color.BLACK));

        // PSD columns
        double[] psd = s.getPsd();
        for (double val : psd) {
            row.addView(createCell(context, String.format("%.1f%%", val), false, Color.BLACK));
        }

        tableLayout.addView(row);
        plotData.put(s.getId(), psd);
    }

    private TextView createCell(Context context, String text, boolean bold, int textColor) {
        TextView tv = new TextView(context);
        tv.setLayoutParams(new LinearLayout.LayoutParams(140, ViewGroup.LayoutParams.WRAP_CONTENT));
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(12f);
        if (bold) {
            tv.setTypeface(null, Typeface.BOLD);
        }
        return tv;
    }
}
