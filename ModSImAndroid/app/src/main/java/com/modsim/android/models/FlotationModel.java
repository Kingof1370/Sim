package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Flotation Bank Model (FLTN)
 * Solves Klimpel's first-order flotation kinetics in series cells for multi-component streams.
 * Parameters:
 * 0: Base flotation rate constant k (min^-1) for valuable mineral
 * 1: Ultimate maximum recovery R_infinity (0.0 - 1.0)
 * 2: Number of cells in series
 * 3: Bank slurry volume (m³)
 */
public class FlotationModel extends UnitModel {

    public FlotationModel(String id) {
        super(id, "FLTN", 4);
        // Default parameters
        parameters[0] = 0.4;  // k = 0.4 min^-1 for valuable mineral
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

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;
        int numComps = Stream.NUM_COMPONENTS;

        double[] feedPsd = in.getPsd();
        double[] concPsd = new double[numClasses];
        double[] tailsPsd = new double[numClasses];

        double[] inCompFlows = in.getComponentFlows();
        double[] concCompFlows = new double[numComps];
        double[] tailsCompFlows = new double[numComps];

        double concentrateSolidFlow = 0;
        double tailingsSolidFlow = 0;

        // Mineral-specific floatability kinetics
        // c=0 (Valuable): highly floatable, k = k_base
        // c=1 (Pyrite): moderately floatable/depressed, k = k_base * 0.25
        // c=2 (Gangue): non-floatable, entrained only, k = 0.005
        double[] kineticFactors = {1.0, 0.25, 0.012};

        for (int i = 0; i < numClasses; i++) {
            double dp = sizeClasses[i];

            // Size-dependent floatability modifier f_size (bell curve peaking at 0.1 mm)
            double f_size = 1.0;
            if (dp > 0) {
                f_size = 3.0 * dp / ( (dp + 0.1) * (dp + 0.1) );
                f_size = Math.max(0.05, Math.min(1.2, f_size));
            }

            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracConcClass = 0;
            double fracTailsClass = 0;

            for (int c = 0; c < numComps; c++) {
                double k_comp = k_base * kineticFactors[c] * f_size;

                // Klimpel's first-order flotation series cell recovery
                double recovery = R_inf * (1.0 - Math.pow(1.0 / (1.0 + k_comp * tauCell), numCells));
                // Quartz is non-floatable, so bound ultimate recovery for gangue
                if (c == 2) {
                    recovery = Math.min(0.08, recovery); // only minor entrainment
                }
                recovery = Math.max(0.0, Math.min(0.99, recovery));

                double compMassInClass = inCompFlows[c] * fracFeed;
                double concCompMass = compMassInClass * recovery;
                double tailsCompMass = compMassInClass * (1.0 - recovery);

                concCompFlows[c] += concCompMass;
                tailsCompFlows[c] += tailsCompMass;

                fracConcClass += concCompMass;
                fracTailsClass += tailsCompMass;
            }

            concentrateSolidFlow += fracConcClass;
            tailingsSolidFlow += fracTailsClass;

            concPsd[i] = fracConcClass;
            tailsPsd[i] = fracTailsClass;
        }

        // Reconstruct cumulative PSDs
        double cumConc = 0;
        double cumTails = 0;
        for (int i = 0; i < numClasses; i++) {
            cumConc += concPsd[i];
            cumTails += tailsPsd[i];
            concPsd[i] = cumConc;
            tailsPsd[i] = cumTails;
        }

        // Normalize PSDs
        if (concentrateSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                concPsd[i] = (concPsd[i] / concentrateSolidFlow) * 100.0;
                if (concPsd[i] > 100.0) concPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) concPsd[i] = 100.0;
        }

        if (tailingsSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                tailsPsd[i] = (tailsPsd[i] / tailingsSolidFlow) * 100.0;
                if (tailsPsd[i] > 100.0) tailsPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) tailsPsd[i] = 100.0;
        }

        concentrate.setSolidFlowRate(concentrateSolidFlow);
        concentrate.setPsd(concPsd);
        concentrate.setComponentFlows(concCompFlows);

        tailings.setSolidFlowRate(tailingsSolidFlow);
        tailings.setPsd(tailsPsd);
        tailings.setComponentFlows(tailsCompFlows);

        // Water distribution: flotation froth contains some water (typically 10-15% of feed water)
        double concWaterFlow = totalWaterFlow * 0.12;
        double tailsWaterFlow = totalWaterFlow - concWaterFlow;

        concentrate.setWaterFlowRate(concWaterFlow);
        tailings.setWaterFlowRate(tailsWaterFlow);
    }
}
