package com.modsim.android.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import com.modsim.android.core.Stream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PSDPlotView extends View {

    private Map<String, double[]> streamPsds = new HashMap<>();
    private List<Integer> colors = new ArrayList<>();

    private Paint gridPaint;
    private Paint axisPaint;
    private Paint curvePaint;
    private Paint textPaint;

    public PSDPlotView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        gridPaint = new Paint();
        gridPaint.setColor(Color.parseColor("#E0E0E0"));
        gridPaint.setStrokeWidth(2f);
        gridPaint.setAntiAlias(true);

        axisPaint = new Paint();
        axisPaint.setColor(Color.BLACK);
        axisPaint.setStrokeWidth(4f);
        axisPaint.setAntiAlias(true);

        curvePaint = new Paint();
        curvePaint.setStyle(Paint.Style.STROKE);
        curvePaint.setStrokeWidth(5f);
        curvePaint.setAntiAlias(true);

        textPaint = new Paint();
        textPaint.setColor(Color.BLACK);
        textPaint.setTextSize(24f);
        textPaint.setAntiAlias(true);

        // Standard palette
        colors.add(Color.RED);
        colors.add(Color.BLUE);
        colors.add(Color.parseColor("#388E3C")); // green
        colors.add(Color.parseColor("#8E24AA")); // purple
        colors.add(Color.parseColor("#F57C00")); // orange
        colors.add(Color.CYAN);
    }

    public void setStreamPsds(Map<String, double[]> psds) {
        this.streamPsds = psds;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int paddingLeft = 80;
        int paddingBottom = 60;
        int paddingTop = 40;
        int paddingRight = 40;

        int width = getWidth() - paddingLeft - paddingRight;
        int height = getHeight() - paddingTop - paddingBottom;

        if (width <= 0 || height <= 0) return;

        // Draw background
        canvas.drawColor(Color.WHITE);

        // Draw axes
        canvas.drawLine(paddingLeft, paddingTop, paddingLeft, paddingTop + height, axisPaint); // Y axis
        canvas.drawLine(paddingLeft, paddingTop + height, paddingLeft + width, paddingTop + height, axisPaint); // X axis

        // Draw Y axis labels (0% to 100% cumulative passing)
        for (int pct = 0; pct <= 100; pct += 20) {
            float y = paddingTop + height - (pct * height / 100f);
            canvas.drawLine(paddingLeft - 8, y, paddingLeft, y, axisPaint);
            canvas.drawText(pct + "%", paddingLeft - 70, y + 8, textPaint);
            // Grid line
            if (pct > 0) {
                canvas.drawLine(paddingLeft, y, paddingLeft + width, y, gridPaint);
            }
        }

        // Draw X axis labels (particle size log scale or geometric division)
        // Since SIZE_CLASSES range is 0.01 to 50.0 mm
        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;

        for (int i = 0; i < numClasses; i += 2) {
            float x = paddingLeft + (i * width / (float) (numClasses - 1));
            canvas.drawLine(x, paddingTop + height, x, paddingTop + height + 8, axisPaint);

            String sizeStr = String.format("%.2f", sizeClasses[i]);
            canvas.drawText(sizeStr, x - 25, paddingTop + height + 40, textPaint);
            // Grid line
            canvas.drawLine(x, paddingTop, x, paddingTop + height, gridPaint);
        }

        // Draw PSD curves
        int colorIdx = 0;
        for (Map.Entry<String, double[]> entry : streamPsds.entrySet()) {
            String streamId = entry.getKey();
            double[] psd = entry.getValue();

            Path path = new Path();
            for (int i = 0; i < numClasses; i++) {
                float x = paddingLeft + (i * width / (float) (numClasses - 1));
                float y = paddingTop + height - ((float) psd[i] * height / 100f);

                if (i == 0) {
                    path.moveTo(x, y);
                } else {
                    path.lineTo(x, y);
                }
            }

            int color = colors.get(colorIdx % colors.size());
            curvePaint.setColor(color);
            canvas.drawPath(path, curvePaint);

            // Draw legend text in top-left
            Paint legendPaint = new Paint(textPaint);
            legendPaint.setColor(color);
            legendPaint.setFakeBoldText(true);
            canvas.drawText(streamId, paddingLeft + 20 + colorIdx * 100, paddingTop + 25, legendPaint);

            colorIdx++;
        }
    }
}
