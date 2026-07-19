package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Elutriator Model (ELUT)
 * Parameters:
 * 0: Bypass fraction (fraction of water reporting to underflow)
 * 1: Sharpness index
 * 2: V50 separation velocity (cm/s)
 * 3: Particle sphericity (0.1 - 1.0)
 */
public class ElutriatorModel extends UnitModel {

    public ElutriatorModel(String id) {
        super(id, "ELUT", 4);
        // Default parameters
        parameters[0] = 0.15; // 15% bypass
        parameters[1] = 2.0;  // Sharpness = 2.0
        parameters[2] = 5.0;  // V50 = 5.0 cm/s
        parameters[3] = 0.8;  // Sphericity = 0.8
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream underflow = outputs.get(0);
        Stream overflow = outputs.get(1);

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

        double bypass = parameters[0];
        double sharpness = parameters[1];
        double v50 = parameters[2];
        double sphericity = parameters[3];

        double[] feedPsd = in.getPsd();
        double[] underPsd = new double[Stream.NUM_SIZE_CLASSES];
        double[] overPsd = new double[Stream.NUM_SIZE_CLASSES];

        double underflowSolidFlow = 0;
        double overflowSolidFlow = 0;

        double[] sizeClasses = Stream.SIZE_CLASSES;

        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i]; // in mm

            // Calculate terminal settling velocity Vt in cm/s
            double Vt = 0;
            if (dp > 0 && solidDensity > 1.0) {
                // Approximate mineral particle terminal settling velocity in water (cm/s)
                Vt = 8.5 * Math.pow(dp, 1.2) * Math.sqrt(solidDensity - 1.0) * sphericity;
            }

            // Logistic partition curve to underflow
            double y_i = bypass;
            if (Vt > 0 && v50 > 0) {
                double exponent = -sharpness * Math.log(Vt / v50);
                // Clamp exponent to avoid overflow
                exponent = Math.max(-20.0, Math.min(20.0, exponent));
                double p = 1.0 / (1.0 + Math.exp(exponent));
                y_i = bypass + (1.0 - bypass) * p;
            }
            y_i = Math.max(0.0, Math.min(1.0, y_i));

            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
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

        // Water reports to underflow according to bypass parameter
        double underWaterFlow = totalWaterFlow * bypass;
        double overWaterFlow = totalWaterFlow - underWaterFlow;

        underflow.setWaterFlowRate(underWaterFlow);
        overflow.setWaterFlowRate(overWaterFlow);
    }
}
