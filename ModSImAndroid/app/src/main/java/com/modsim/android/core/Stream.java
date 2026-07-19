package com.modsim.android.core;

import java.util.Arrays;

public class Stream {
    public static final int NUM_SIZE_CLASSES = 15;
    public static final int NUM_COMPONENTS = 3; // 1: Valuable Mineral (e.g. Chalcopyrite), 2: Pyrite, 3: Gangue (Quartz)

    public static final double[] SIZE_CLASSES = {
        0.01, 0.02, 0.05, 0.1, 0.2, 0.3, 0.5, 0.7, 1.0, 2.0, 5.0, 10.0, 15.0, 25.0, 50.0
    };

    private String id;
    private String sourceUnitId;
    private String destUnitId;

    private double solidFlowRate;   // Total solid flow (t/h)
    private double waterFlowRate;   // Water flow (m³/h)
    private double[] componentFlows; // Mass flows of each component (t/h)
    private double[] componentDensities; // Densities of each component (t/m³)
    private double[] psd;           // Cumulative % passing

    public Stream(String id) {
        this.id = id;
        this.solidFlowRate = 0;
        this.waterFlowRate = 0;
        this.componentFlows = new double[NUM_COMPONENTS];
        this.componentDensities = new double[]{4.2, 4.8, 2.65}; // Chalcopyrite, Pyrite, Quartz
        this.psd = new double[NUM_SIZE_CLASSES];
        for (int i = 0; i < NUM_SIZE_CLASSES; i++) {
            this.psd[i] = 100.0;
        }
    }

    public Stream(String id, double solidFlowRate, double waterFlowRate, double[] componentFlows, double[] psd) {
        this.id = id;
        this.solidFlowRate = solidFlowRate;
        this.waterFlowRate = waterFlowRate;
        this.componentFlows = new double[NUM_COMPONENTS];
        if (componentFlows != null && componentFlows.length == NUM_COMPONENTS) {
            System.arraycopy(componentFlows, 0, this.componentFlows, 0, NUM_COMPONENTS);
        } else {
            this.componentFlows[0] = solidFlowRate * 0.05;
            this.componentFlows[1] = solidFlowRate * 0.10;
            this.componentFlows[2] = solidFlowRate * 0.85;
        }
        this.componentDensities = new double[]{4.2, 4.8, 2.65};
        this.psd = new double[NUM_SIZE_CLASSES];
        if (psd != null && psd.length == NUM_SIZE_CLASSES) {
            System.arraycopy(psd, 0, this.psd, 0, NUM_SIZE_CLASSES);
        } else {
            Arrays.fill(this.psd, 100.0);
        }
    }

    public Stream(String id, double solidFlowRate, double waterFlowRate, double solidDensity, double[] psd) {
        this.id = id;
        this.solidFlowRate = solidFlowRate;
        this.waterFlowRate = waterFlowRate;
        this.componentFlows = new double[NUM_COMPONENTS];
        this.componentFlows[0] = solidFlowRate * 0.05;
        this.componentFlows[1] = solidFlowRate * 0.10;
        this.componentFlows[2] = solidFlowRate * 0.85;
        this.componentDensities = new double[]{4.2, 4.8, 2.65};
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

    public double[] getComponentFlows() {
        return componentFlows;
    }

    public void setComponentFlows(double[] componentFlows) {
        if (componentFlows != null && componentFlows.length == NUM_COMPONENTS) {
            System.arraycopy(componentFlows, 0, this.componentFlows, 0, NUM_COMPONENTS);
        }
    }

    public double[] getComponentDensities() {
        return componentDensities;
    }

    public double getSolidDensity() {
        // Calculate weighted average density based on component flows:
        // Density = TotalMass / TotalVolume = Sum(m_j) / Sum(m_j / rho_j)
        double totalVolume = 0;
        double totalMass = 0;
        for (int j = 0; j < NUM_COMPONENTS; j++) {
            totalMass += componentFlows[j];
            totalVolume += componentFlows[j] / componentDensities[j];
        }
        if (totalVolume <= 0) return 2.7;
        return totalMass / totalVolume;
    }

    // Setter for legacy compatibility
    public void setSolidDensity(double density) {
        // Do nothing or scale component densities proportionately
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

    public double[] getAssays() {
        // Returns percentage of each mineral in the solid
        double[] assays = new double[NUM_COMPONENTS];
        if (solidFlowRate <= 0) return assays;
        for (int j = 0; j < NUM_COMPONENTS; j++) {
            assays[j] = (componentFlows[j] / solidFlowRate) * 100.0;
        }
        return assays;
    }

    public Stream copy() {
        Stream copy = new Stream(id, solidFlowRate, waterFlowRate, componentFlows, psd);
        copy.setSourceUnitId(sourceUnitId);
        copy.setDestUnitId(destUnitId);
        return copy;
    }
}
