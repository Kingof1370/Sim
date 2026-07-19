package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Hydrocyclone Classifier Model (WICY)
 * Parameters:
 * 0: Cyclone diameter Dc (mm)
 * 1: Vortex finder diameter Do (mm)
 * 2: Apex diameter Du (mm)
 * 3: Inlet diameter Di (mm)
 * 4: Feed water percent (for info/not used directly)
 * 5: Sharpness index m
 */
public class CycloneModel extends UnitModel {

    public CycloneModel(String id) {
        super(id, "WICY", 6);
        // Default parameters
        parameters[0] = 250.0; // 250 mm diameter
        parameters[1] = 75.0;  // 75 mm vortex finder
        parameters[2] = 50.0;  // 50 mm apex
        parameters[3] = 60.0;  // 60 mm inlet
        parameters[4] = 70.0;  // info
        parameters[5] = 2.5;   // m = 2.5 sharpness index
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

        double Dc = parameters[0];
        double Do = parameters[1];
        double Du = parameters[2];
        double Di = parameters[3];
        double m = parameters[5];

        // Volumetric concentration of solids Cv
        double liquidDensity = 1.0;
        double solidVolFlow = solidDensity > 0 ? totalSolidFlow / solidDensity : 0;
        double totalVolFlow = solidVolFlow + totalWaterFlow / liquidDensity;
        double Cv = totalVolFlow > 0 ? (solidVolFlow / totalVolFlow) * 100.0 : 0;

        // Base corrected cut size d50c (in microns)
        double d50c_microns = 10.0 * Math.pow(Dc, 0.6) * Math.pow(Do, 0.8) * Math.pow(Di, 0.4)
                              / Math.pow(Du, 0.9) * (1.0 + 0.04 * Cv);
        if (d50c_microns <= 0) d50c_microns = 50.0;
        double d50c_base = d50c_microns / 1000.0; // in mm

        // Bypass Rf (fraction of feed water reporting to underflow)
        double Rf = 0.8 * Math.pow(Du / Do, 1.8) * Math.pow(Dc / 100.0, -0.3);
        Rf = Math.max(0.05, Math.min(0.75, Rf));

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

        // Get mineral densities
        double[] densities = in.getComponentDensities();

        // Calculate recovery to underflow for each size class & mineral component
        for (int i = 0; i < numClasses; i++) {
            double dp = sizeClasses[i];
            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracUnderClass = 0;
            double fracOverClass = 0;

            for (int c = 0; c < numComps; c++) {
                // Mineral-specific cut point d50c_c (due to density effect)
                double rho_c = densities[c];
                double d50c_c = d50c_base * Math.sqrt((2.7 - 1.0) / (rho_c - 1.0));
                if (d50c_c <= 0) d50c_c = d50c_base;

                double yc = 0;
                if (dp > 0 && d50c_c > 0) {
                    yc = 1.0 - Math.exp(-0.693 * Math.pow(dp / d50c_c, m));
                }

                // Recovery to underflow
                double y_ic = Rf + (1.0 - Rf) * yc;
                y_ic = Math.max(0.0, Math.min(1.0, y_ic));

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

        // Normalize PSDs to percentage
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

        // Water distribution based on bypass Rf
        double underWaterFlow = totalWaterFlow * Rf;
        double overWaterFlow = totalWaterFlow - underWaterFlow;

        underflow.setWaterFlowRate(underWaterFlow);
        overflow.setWaterFlowRate(overWaterFlow);
    }
}
