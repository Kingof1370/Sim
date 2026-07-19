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

        double bypass = parameters[0];
        double sharpness = parameters[1];
        double v50 = parameters[2];
        double sphericity = parameters[3];

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;
        int numComps = Stream.NUM_COMPONENTS;

        double[] feedPsd = in.getPsd();
        double[] underPsd = new double[numClasses];
        double[] overPsd = new double[numClasses];

        double[] inCompFlows = in.getComponentFlows();
        double[] underCompFlows = new double[numComps];
        double[] overCompFlows = new double[numComps];

        double underflowSolidFlow = 0;
        double overflowSolidFlow = 0;

        double[] densities = in.getComponentDensities();

        for (int i = 0; i < numClasses; i++) {
            double dp = sizeClasses[i]; // in mm
            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracUnderClass = 0;
            double fracOverClass = 0;

            for (int c = 0; c < numComps; c++) {
                double rho_c = densities[c];

                // Calculate terminal settling velocity Vt in cm/s for this specific mineral
                double Vt = 0;
                if (dp > 0 && rho_c > 1.0) {
                    Vt = 8.5 * Math.pow(dp, 1.2) * Math.sqrt(rho_c - 1.0) * sphericity;
                }

                // Logistic partition curve to underflow
                double y_ic = bypass;
                if (Vt > 0 && v50 > 0) {
                    double exponent = -sharpness * Math.log(Vt / v50);
                    exponent = Math.max(-20.0, Math.min(20.0, exponent));
                    double p = 1.0 / (1.0 + Math.exp(exponent));
                    y_ic = bypass + (1.0 - bypass) * p;
                }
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

        // Water reports to underflow according to bypass parameter
        double underWaterFlow = totalWaterFlow * bypass;
        double overWaterFlow = totalWaterFlow - underWaterFlow;

        underflow.setWaterFlowRate(underWaterFlow);
        overflow.setWaterFlowRate(overWaterFlow);
    }
}
