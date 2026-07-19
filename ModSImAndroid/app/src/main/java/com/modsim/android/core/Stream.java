package com.modsim.android.core;

import java.util.Arrays;

public class Stream {
    public static final int NUM_SIZE_CLASSES = 15;

    // Geometric size classes in millimeters
    public static final double[] SIZE_CLASSES = {
        0.01, 0.02, 0.05, 0.1, 0.2, 0.3, 0.5, 0.7, 1.0, 2.0, 5.0, 10.0, 15.0, 25.0, 50.0
    };

    private String id;
    private String sourceUnitId;
    private String destUnitId;

    private double solidFlowRate;  // t/h
    private double waterFlowRate;  // m³/h
    private double solidDensity;   // t/m³
    private double[] psd;          // Cumulative % passing

    public Stream(String id) {
        this.id = id;
        this.solidFlowRate = 0;
        this.waterFlowRate = 0;
        this.solidDensity = 2.7; // default for silica/ore
        this.psd = new double[NUM_SIZE_CLASSES];
        // Default flat PSD
        for (int i = 0; i < NUM_SIZE_CLASSES; i++) {
            this.psd[i] = 100.0;
        }
    }

    public Stream(String id, double solidFlowRate, double waterFlowRate, double solidDensity, double[] psd) {
        this.id = id;
        this.solidFlowRate = solidFlowRate;
        this.waterFlowRate = waterFlowRate;
        this.solidDensity = solidDensity;
        this.psd = new double[NUM_SIZE_CLASSES];
        if (psd != null && psd.length == NUM_SIZE_CLASSES) {
            System.arraycopy(psd, 0, this.psd, 0, NUM_SIZE_CLASSES);
        } else {
            Arrays.fill(this.psd, 100.0);
        }
    }

    public String getId() {
        return id;
    }

    public String getSourceUnitId() {
        return sourceUnitId;
    }

    public void setSourceUnitId(String sourceUnitId) {
        this.sourceUnitId = sourceUnitId;
    }

    public String getDestUnitId() {
        return destUnitId;
    }

    public void setDestUnitId(String destUnitId) {
        this.destUnitId = destUnitId;
    }

    public double getSolidFlowRate() {
        return solidFlowRate;
    }

    public void setSolidFlowRate(double solidFlowRate) {
        this.solidFlowRate = solidFlowRate;
    }

    public double getWaterFlowRate() {
        return waterFlowRate;
    }

    public void setWaterFlowRate(double waterFlowRate) {
        this.waterFlowRate = waterFlowRate;
    }

    public double getSolidDensity() {
        return solidDensity;
    }

    public void setSolidDensity(double solidDensity) {
        this.solidDensity = solidDensity;
    }

    public double[] getPsd() {
        return psd;
    }

    public void setPsd(double[] psd) {
        if (psd != null && psd.length == NUM_SIZE_CLASSES) {
            System.arraycopy(psd, 0, this.psd, 0, NUM_SIZE_CLASSES);
        }
    }

    public double getPercentSolids() {
        double totalFlow = solidFlowRate + waterFlowRate;
        if (totalFlow <= 0) return 0;
        return (solidFlowRate / totalFlow) * 100.0;
    }

    public Stream copy() {
        Stream copy = new Stream(id, solidFlowRate, waterFlowRate, solidDensity, psd);
        copy.setSourceUnitId(sourceUnitId);
        copy.setDestUnitId(destUnitId);
        return copy;
    }
}
