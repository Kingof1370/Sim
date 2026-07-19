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
 * 4: Feed water percent (not used directly, calculated from stream instead)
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
        parameters[4] = 70.0;  // Default 70% water in feed (for info)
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

        // Corrected cut size d50c (in microns)
        double d50c_microns = 10.0 * Math.pow(Dc, 0.6) * Math.pow(Do, 0.8) * Math.pow(Di, 0.4)
                              / Math.pow(Du, 0.9) * (1.0 + 0.04 * Cv);
        if (d50c_microns <= 0) d50c_microns = 50.0;
        double d50c = d50c_microns / 1000.0; // in mm

        // Bypass Rf (fraction of feed water reporting to underflow)
        double Rf = 0.8 * Math.pow(Du / Do, 1.8) * Math.pow(Dc / 100.0, -0.3);
        Rf = Math.max(0.05, Math.min(0.75, Rf));

        double[] feedPsd = in.getPsd();
        double[] underPsd = new double[Stream.NUM_SIZE_CLASSES];
        double[] overPsd = new double[Stream.NUM_SIZE_CLASSES];

        double underflowSolidFlow = 0;
        double overflowSolidFlow = 0;

        double[] sizeClasses = Stream.SIZE_CLASSES;

        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i];

            double yc = 0;
            if (dp > 0 && d50c > 0) {
                yc = 1.0 - Math.exp(-0.693 * Math.pow(dp / d50c, m));
            }

            // Total recovery to underflow
            double y_i = Rf + (1.0 - Rf) * yc;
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

        // Normalize PSDs to percentage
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

        // Water distribution based on bypass Rf
        double underWaterFlow = totalWaterFlow * Rf;
        double overWaterFlow = totalWaterFlow - underWaterFlow;

        underflow.setWaterFlowRate(underWaterFlow);
        overflow.setWaterFlowRate(overWaterFlow);
    }
}
