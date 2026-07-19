package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Dense Medium Cyclone Model (DMCY)
 * Parameters:
 * 0: Operating density of medium / target cut point (t/m³)
 * 1: Cyclone diameter (mm)
 * 2: Model Selector (1=Gottfried-Jacobsen, 2=Cutpoint shift)
 */
public class DenseMediumCyclone extends UnitModel {

    public DenseMediumCyclone(String id) {
        super(id, "DMCY", 3);
        // Default parameters
        parameters[0] = 2.8;   // 2.8 t/m³ medium density
        parameters[1] = 350.0; // 350 mm cyclone diameter
        parameters[2] = 1.0;   // Gottfried-Jacobsen selector
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream underflow = outputs.get(0); // Coarse/Heavy (Heavies)
        Stream overflow = outputs.get(1);  // Fine/Light (Lights)

        if (inputs.isEmpty()) {
            underflow.setSolidFlowRate(0);
            underflow.setWaterFlowRate(0);
            overflow.setSolidFlowRate(0);
            overflow.setWaterFlowRate(0);
            return;
        }

        Stream in = inputs.get(0);
        double totalSolidFlow = in.getSolidFlowRate();
        double totalWaterFlow = in.getWaterFlowRate();

        double mediumDensity = parameters[0];
        double diameter = parameters[1];

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;
        int numComps = Stream.NUM_COMPONENTS;

        double[] inCompFlows = in.getComponentFlows();
        double[] underCompFlows = new double[numComps];
        double[] overCompFlows = new double[numComps];

        double[] feedPsd = in.getPsd();
        double[] underPsd = new double[numClasses];
        double[] overPsd = new double[numClasses];

        double underflowSolidFlow = 0;
        double overflowSolidFlow = 0;

        double[] densities = in.getComponentDensities();

        // Solve density-based partition for each component and size class
        for (int i = 0; i < numClasses; i++) {
            double dp = sizeClasses[i];
            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracUnderClass = 0;
            double fracOverClass = 0;

            for (int c = 0; c < numComps; c++) {
                double rho_c = densities[c];

                // Gottfried-Jacobsen Tromp curve partition coefficient to underflow (Heavies)
                // y = 1 / (1 + exp(-ep * (rho_c - medium_density)))
                double ep = 14.0; // sharpness of density separation
                double y_density = 1.0 / (1.0 + Math.exp(-ep * (rho_c - mediumDensity)));

                // Size-dependent classification in cyclone (larger particles separate more cleanly)
                double d50_size = 0.03 * (diameter / 100.0) * (3.0 / (rho_c - 1.0 + 1e-3));
                double y_size = 1.0 / (1.0 + Math.exp(-3.0 * (dp / d50_size - 1.0)));

                // Combined recovery to underflow
                double y_ic = y_density * 0.90 + y_size * 0.10;
                y_ic = Math.max(0.01, Math.min(0.99, y_ic));

                double compMassInClass = inCompFlows[c] * fracFeed;
                double underCompMass = compMassInClass * y_ic;
                double overCompMass = compMassInClass * (1.0 - y_ic);

                underCompFlows[c] += underCompMass;
                overCompFlows[c] += overCompMass;

                fracUnderClass += underCompMass;
                fracOverClass += overCompMass;
            }

            underflowSolidFlow += fracUnderClass;
            overflowSolidFlow += fracOverClass;

            underPsd[i] = fracUnderClass;
            overPsd[i] = fracOverClass;
        }

        // Reconstruct cumulative PSDs
        double cumUnder = 0;
        double cumOver = 0;
        for (int i = 0; i < numClasses; i++) {
            cumUnder += underPsd[i];
            cumOver += overPsd[i];
            underPsd[i] = cumUnder;
            overPsd[i] = cumOver;
        }

        // Normalize PSDs
        if (underflowSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                underPsd[i] = (underPsd[i] / underflowSolidFlow) * 100.0;
                if (underPsd[i] > 100.0) underPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) underPsd[i] = 100.0;
        }

        if (overflowSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                overPsd[i] = (overPsd[i] / overflowSolidFlow) * 100.0;
                if (overPsd[i] > 100.0) overPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) overPsd[i] = 100.0;
        }

        underflow.setSolidFlowRate(underflowSolidFlow);
        underflow.setPsd(underPsd);
        underflow.setComponentFlows(underCompFlows);

        overflow.setSolidFlowRate(overflowSolidFlow);
        overflow.setPsd(overPsd);
        overflow.setComponentFlows(overCompFlows);

        // Water recovery to underflow (DMCY runs with low water bypass)
        double underWaterFlow = totalWaterFlow * 0.15;
        double overWaterFlow = totalWaterFlow - underWaterFlow;

        underflow.setWaterFlowRate(underWaterFlow);
        overflow.setWaterFlowRate(overWaterFlow);
    }
}
