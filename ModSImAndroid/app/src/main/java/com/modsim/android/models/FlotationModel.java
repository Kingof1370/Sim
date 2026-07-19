package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Flotation Bank Model (FLTN)
 * Solves Klimpel's first-order flotation kinetics in series cells.
 * Parameters:
 * 0: Flotation rate constant k (min^-1)
 * 1: Ultimate maximum recovery R_infinity (0.0 - 1.0)
 * 2: Number of cells in series
 * 3: Bank slurry volume (m³)
 */
public class FlotationModel extends UnitModel {

    public FlotationModel(String id) {
        super(id, "FLTN", 4);
        // Default parameters
        parameters[0] = 0.4;  // k = 0.4 min^-1
        parameters[1] = 0.90; // R_inf = 90%
        parameters[2] = 5.0;  // 5 cells in series
        parameters[3] = 12.0; // 12 m³ volume
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream concentrate = outputs.get(0);
        Stream tailings = outputs.get(1);

        if (inputs.isEmpty()) {
            concentrate.setSolidFlowRate(0);
            concentrate.setWaterFlowRate(0);
            tailings.setSolidFlowRate(0);
            tailings.setWaterFlowRate(0);
            return;
        }

        Stream in = inputs.get(0);
        double totalSolidFlow = in.getSolidFlowRate();
        double totalWaterFlow = in.getWaterFlowRate();
        double solidDensity = in.getSolidDensity();

        double k_base = parameters[0];
        double R_inf = parameters[1];
        double numCells = Math.max(1.0, parameters[2]);
        double bankVolume = parameters[3];

        // Slurry flow rate (m³/h)
        double feedSlurryVolFlow = (solidDensity > 0 ? totalSolidFlow / solidDensity : 0) + totalWaterFlow;

        // Residence time per cell (minutes)
        double tauOverall = 10.0; // nominal 10 minutes fallback
        if (feedSlurryVolFlow > 0) {
            tauOverall = (bankVolume / feedSlurryVolFlow) * 60.0;
        }
        double tauCell = tauOverall / numCells;
        tauCell = Math.max(0.1, Math.min(100.0, tauCell));

        double[] feedPsd = in.getPsd();
        double[] concPsd = new double[Stream.NUM_SIZE_CLASSES];
        double[] tailsPsd = new double[Stream.NUM_SIZE_CLASSES];

        double concentrateSolidFlow = 0;
        double tailingsSolidFlow = 0;

        double[] sizeClasses = Stream.SIZE_CLASSES;

        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i];

            // Size-dependent floatability modifier f_size
            double f_size = 1.0;
            if (dp > 0) {
                // Peak-shaped curve
                f_size = 3.0 * dp / ( (dp + 0.05) * (dp + 0.05) );
                f_size = Math.max(0.1, Math.min(1.2, f_size));
            }

            double k_i = k_base * f_size;

            // Flotation recovery in N perfectly-mixed cells in series
            double recovery = R_inf * (1.0 - Math.pow(1.0 / (1.0 + k_i * tauCell), numCells));
            recovery = Math.max(0.0, Math.min(0.99, recovery));

            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracConc = fracFeed * recovery;
            double fracTails = fracFeed * (1.0 - recovery);

            concentrateSolidFlow += fracConc * totalSolidFlow;
            tailingsSolidFlow += fracTails * totalSolidFlow;

            concPsd[i] = fracConc * totalSolidFlow;
            tailsPsd[i] = fracTails * totalSolidFlow;
        }

        // Reconstruct cumulative PSDs
        double cumConc = 0;
        double cumTails = 0;
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            cumConc += concPsd[i];
            cumTails += tailsPsd[i];
            concPsd[i] = cumConc;
            tailsPsd[i] = cumTails;
        }

        // Normalize PSDs
        if (concentrateSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                concPsd[i] = (concPsd[i] / concentrateSolidFlow) * 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) concPsd[i] = 100.0;
        }

        if (tailingsSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                tailsPsd[i] = (tailsPsd[i] / tailingsSolidFlow) * 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) tailsPsd[i] = 100.0;
        }

        concentrate.setSolidFlowRate(concentrateSolidFlow);
        concentrate.setSolidDensity(solidDensity);
        concentrate.setPsd(concPsd);

        tailings.setSolidFlowRate(tailingsSolidFlow);
        tailings.setSolidDensity(solidDensity);
        tailings.setPsd(tailsPsd);

        // Water distribution:
        double concWaterFlow = totalWaterFlow * 0.10;
        double tailsWaterFlow = totalWaterFlow - concWaterFlow;

        concentrate.setWaterFlowRate(concWaterFlow);
        tailings.setWaterFlowRate(tailsWaterFlow);
    }
}
