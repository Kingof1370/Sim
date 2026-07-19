package com.modsim.android.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import com.modsim.android.core.Flowsheet;
import com.modsim.android.core.Stream;
import com.modsim.android.models.UnitModel;
import java.util.HashMap;
import java.util.Map;

public class FlowsheetView extends View {

    public interface OnNodeSelectedListener {
        void onNodeSelected(UnitModel unit);
        void onCanvasSelected();
    }

    private Flowsheet flowsheet;
    private OnNodeSelectedListener listener;

    private Paint nodePaint;
    private Paint selectedNodePaint;
    private Paint textPaint;
    private Paint linePaint;
    private Paint arrowPaint;

    // Node coordinates in canvas space
    private Map<String, NodePos> nodePositions = new HashMap<>();

    private String selectedUnitId = null;
    private String sourceConnectionUnitId = null;

    private float lastX, lastY;
    private boolean isDragging = false;

    public FlowsheetView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        nodePaint = new Paint();
        nodePaint.setColor(Color.parseColor("#0D47A1")); // Deep blue
        nodePaint.setStyle(Paint.Style.FILL);
        nodePaint.setAntiAlias(true);

        selectedNodePaint = new Paint();
        selectedNodePaint.setColor(Color.parseColor("#FF6F00")); // Deep orange
        selectedNodePaint.setStyle(Paint.Style.STROKE);
        selectedNodePaint.setStrokeWidth(6f);
        selectedNodePaint.setAntiAlias(true);

        textPaint = new Paint();
        textPaint.setColor(Color.BLACK);
        textPaint.setTextSize(32f);
        textPaint.setAntiAlias(true);
        textPaint.setTextAlign(Paint.Align.CENTER);

        linePaint = new Paint();
        linePaint.setColor(Color.parseColor("#37474F")); // Blue grey
        linePaint.setStrokeWidth(5f);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setAntiAlias(true);

        arrowPaint = new Paint();
        arrowPaint.setColor(Color.parseColor("#37474F"));
        arrowPaint.setStyle(Paint.Style.FILL);
        arrowPaint.setAntiAlias(true);
    }

    public void setFlowsheet(Flowsheet flowsheet) {
        this.flowsheet = flowsheet;
        // Assign default grid positions for new units if not present
        if (flowsheet != null) {
            int idx = 0;
            for (String key : flowsheet.getUnits().keySet()) {
                if (!nodePositions.containsKey(key)) {
                    nodePositions.put(key, new NodePos(150f + (idx % 3) * 250f, 150f + (idx / 3) * 200f));
                    idx++;
                }
            }
        }
        invalidate();
    }

    public void setOnNodeSelectedListener(OnNodeSelectedListener listener) {
        this.listener = listener;
    }

    public void addUnitWithPosition(UnitModel unit) {
        if (flowsheet != null) {
            flowsheet.addUnit(unit);
            int idx = nodePositions.size();
            nodePositions.put(unit.getId(), new NodePos(150f + (idx % 3) * 250f, 150f + (idx / 3) * 200f));
            invalidate();
        }
    }

    public void startConnection(String unitId) {
        this.sourceConnectionUnitId = unitId;
        invalidate();
    }

    public void cancelConnection() {
        this.sourceConnectionUnitId = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (flowsheet == null) return;

        // Draw grid
        drawGrid(canvas);

        // Draw Stream Connections (Lines & Arrows)
        for (Stream stream : flowsheet.getStreams().values()) {
            NodePos start = nodePositions.get(stream.getSourceUnitId());
            NodePos end = nodePositions.get(stream.getDestUnitId());
            if (start != null && end != null) {
                drawConnectionLine(canvas, start, end, stream.getId());
            }
        }

        // Draw Units (Boxes)
        for (UnitModel unit : flowsheet.getUnits().values()) {
            NodePos pos = nodePositions.get(unit.getId());
            if (pos != null) {
                // Draw circle or square depending on unit type
                float width = 120f;
                float height = 120f;
                canvas.drawRect(pos.x - width/2, pos.y - height/2, pos.x + width/2, pos.y + height/2, nodePaint);

                // Highlight if selected
                if (unit.getId().equals(selectedUnitId) || unit.getId().equals(sourceConnectionUnitId)) {
                    canvas.drawRect(pos.x - width/2 - 5, pos.y - height/2 - 5, pos.x + width/2 + 5, pos.y + height/2 + 5, selectedNodePaint);
                }

                // Draw short translated Persian label
                String title = unit.getId();
                canvas.drawText(title, pos.x, pos.y + 10f, textPaint);

                // Draw small unit type label
                Paint subText = new Paint(textPaint);
                subText.setTextSize(22f);
                subText.setColor(Color.GRAY);
                canvas.drawText(unit.getType(), pos.x, pos.y + height/2 + 30f, subText);
            }
        }
    }

    private void drawGrid(Canvas canvas) {
        Paint gridPaint = new Paint();
        gridPaint.setColor(Color.parseColor("#E0E0E0"));
        gridPaint.setStrokeWidth(2f);
        for (int i = 0; i < getWidth(); i += 80) {
            canvas.drawLine(i, 0, i, getHeight(), gridPaint);
        }
        for (int j = 0; j < getHeight(); j += 80) {
            canvas.drawLine(0, j, getWidth(), j, gridPaint);
        }
    }

    private void drawConnectionLine(Canvas canvas, NodePos start, NodePos end, String label) {
        canvas.drawLine(start.x, start.y, end.x, end.y, linePaint);

        // Draw Arrow midway
        float midX = (start.x + end.x) / 2;
        float midY = (start.y + end.y) / 2;
        float angle = (float) Math.toDegrees(Math.atan2(end.y - start.y, end.x - start.x));

        Path path = new Path();
        path.moveTo(midX, midY);
        path.lineTo(midX - 25, midY - 12);
        path.lineTo(midX - 25, midY + 12);
        path.close();

        canvas.save();
        canvas.rotate(angle, midX, midY);
        canvas.drawPath(path, arrowPaint);
        canvas.restore();

        // Draw Stream ID Label
        Paint streamText = new Paint();
        streamText.setColor(Color.parseColor("#263238"));
        streamText.setTextSize(24f);
        streamText.setFakeBoldText(true);
        canvas.drawText(label, midX, midY - 15f, streamText);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                selectedUnitId = getUnitAtPosition(x, y);
                if (selectedUnitId != null) {
                    isDragging = true;
                    lastX = x;
                    lastY = y;

                    if (sourceConnectionUnitId != null) {
                        // Complete connection if source is chosen
                        if (!sourceConnectionUnitId.equals(selectedUnitId)) {
                            // Add connection stream
                            String streamId = "S_" + (flowsheet.getStreams().size() + 1);
                            Stream stream = new Stream(streamId);
                            stream.setSourceUnitId(sourceConnectionUnitId);
                            stream.setDestUnitId(selectedUnitId);
                            flowsheet.addStream(stream);
                            sourceConnectionUnitId = null;
                        }
                    } else if (listener != null) {
                        listener.onNodeSelected(flowsheet.getUnits().get(selectedUnitId));
                    }
                } else {
                    selectedUnitId = null;
                    if (listener != null) {
                        listener.onCanvasSelected();
                    }
                }
                invalidate();
                break;

            case MotionEvent.ACTION_MOVE:
                if (isDragging && selectedUnitId != null) {
                    float dx = x - lastX;
                    float dy = y - lastY;
                    NodePos pos = nodePositions.get(selectedUnitId);
                    if (pos != null) {
                        pos.x += dx;
                        pos.y += dy;
                    }
                    lastX = x;
                    lastY = y;
                    invalidate();
                }
                break;

            case MotionEvent.ACTION_UP:
                isDragging = false;
                break;
        }
        return true;
    }

    private String getUnitAtPosition(float x, float y) {
        for (Map.Entry<String, NodePos> entry : nodePositions.entrySet()) {
            NodePos pos = entry.getValue();
            if (Math.abs(pos.x - x) < 80f && Math.abs(pos.y - y) < 80f) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static class NodePos {
        public float x;
        public float y;

        public NodePos(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }
}
