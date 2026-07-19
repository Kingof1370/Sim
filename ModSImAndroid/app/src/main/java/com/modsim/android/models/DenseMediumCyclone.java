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
        parameters[0] = 1.5;   // 1.5 t/m³ medium density
        parameters[1] = 350.0; // 350 mm cyclone diameter
        parameters[2] = 1.0;   // Gottfried-Jacobsen selector
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream underflow = outputs.get(0); // Coarse/Heavy
        Stream overflow = outputs.get(1);  // Fine/Light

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
        double solidDensity = in.getSolidDensity();

        double mediumDensity = parameters[0];
        double diameter = parameters[1];

        // Separation in DMCY is highly dependent on medium density.
        // Let's model size partition curve. Cut size d50 is larger for larger cyclone diameter.
        double d50 = 0.05 * (diameter / 100.0) * (solidDensity / (mediumDensity + 1e-5));
        d50 = Math.max(0.01, Math.min(10.0, d50));

        double[] feedPsd = in.getPsd();
        double[] underPsd = new double[Stream.NUM_SIZE_CLASSES];
        double[] overPsd = new double[Stream.NUM_SIZE_CLASSES];

        double underflowSolidFlow = 0;
        double overflowSolidFlow = 0;

        double[] sizeClasses = Stream.SIZE_CLASSES;

        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i];

            // Partition to underflow (coarse / heavy product)
            double y_i = 0;
            if (dp > 0) {
                // Logistic curve
                double x = dp / d50;
                y_i = 1.0 / (1.0 + Math.exp(-2.5 * (x - 1.0)));
            }
            y_i = Math.max(0.05, Math.min(0.95, y_i));

            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = feedPsd[i] - prevFeedPassing;
            if (fracFeed < 0) fracFeed = 0;

            double fracUnder = fracFeed * y_i;
            double fracOver = fracFeed * (1.0 - y_i);

            underflowSolidFlow += fracUnder * totalSolidFlow;
            overflowSolidFlow += fracOver * totalSolidFlow;

            underPsd[i] = fracUnder * totalSolidFlow;
            overPsd[i] = fracOver * totalSolidFlow;
        }

        // Reconstruct cumulative PSDs
        double cumUnder = 0;
        double cumOver = 0;
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            cumUnder += underPsd[i];
            cumOver += overPsd[i];
            underPsd[i] = cumUnder;
            overPsd[i] = cumOver;
        }

        // Normalize PSDs
        if (underflowSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                underPsd[i] = (underPsd[i] / underflowSolidFlow) * 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) underPsd[i] = 100.0;
        }

        if (overflowSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                overPsd[i] = (overPsd[i] / overflowSolidFlow) * 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) overPsd[i] = 100.0;
        }

        underflow.setSolidFlowRate(underflowSolidFlow);
        underflow.setSolidDensity(solidDensity);
        underflow.setPsd(underPsd);

        overflow.setSolidFlowRate(overflowSolidFlow);
        overflow.setSolidDensity(solidDensity);
        overflow.setPsd(overPsd);

        // Water recovery to underflow
        double underWaterFlow = totalWaterFlow * 0.20; // typically 20% reports to underflow
        double overWaterFlow = totalWaterFlow - underWaterFlow;

        underflow.setWaterFlowRate(underWaterFlow);
        overflow.setWaterFlowRate(overWaterFlow);
    }
}
