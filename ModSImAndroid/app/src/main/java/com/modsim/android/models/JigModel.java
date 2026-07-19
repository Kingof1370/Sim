package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Jig Separator Model (SJIG)
 * Based on King's equilibrium stratification jigging model.
 * Parameters:
 * 0: Relative height of the cutter in the bed (0.0 - 1.0, default 0.40)
 * 1: Specific stratification constant (default 2.0)
 */
public class JigModel extends UnitModel {

    public JigModel(String id) {
        super(id, "SJIG", 2);
        parameters[0] = 0.40; // Cutter height (fraction from bottom)
        parameters[1] = 2.0;  // Stratification coefficient
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream hProduct = outputs.get(0); // Heavy product (Concentrate)
        Stream lProduct = outputs.get(1); // Light product (Tailings)

        if (inputs.isEmpty()) {
            hProduct.setSolidFlowRate(0);
            hProduct.setWaterFlowRate(0);
            lProduct.setSolidFlowRate(0);
            lProduct.setWaterFlowRate(0);
            return;
        }

        Stream in = inputs.get(0);
        double totalSolidFlow = in.getSolidFlowRate();
        double totalWaterFlow = in.getWaterFlowRate();

        double cutterHeight = parameters[0];
        double stratCoeff = parameters[1];

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;
        int numComps = Stream.NUM_COMPONENTS;

        double[] inCompFlows = in.getComponentFlows();
        double[] hCompFlows = new double[numComps];
        double[] lCompFlows = new double[numComps];

        double[] feedPsd = in.getPsd();
        double[] hPsd = new double[numClasses];
        double[] lPsd = new double[numClasses];

        double hSolidFlow = 0;
        double lSolidFlow = 0;

        double[] densities = in.getComponentDensities();

        // King's equilibrium stratification model:
        // Recovery of mineral component c of size dp to the heavy underflow product depends on:
        // - Specific gravity (SG)
        // - Size: Coarser particles stratify much faster and report more sharply.
        for (int i = 0; i < numClasses; i++) {
            double dp = sizeClasses[i];
            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracHClass = 0;
            double fracLClass = 0;

            for (int c = 0; c < numComps; c++) {
                double rho_c = densities[c];

                // Stratification probability increases with size dp and density rho_c
                double velocityRatio = Math.sqrt(rho_c - 1.0) * Math.pow(dp / 1.0, 0.5);
                double normCutter = cutterHeight * stratCoeff;
                if (normCutter <= 0) normCutter = 0.01;

                // Recovery of heavies
                double y_ic = 1.0 / (1.0 + Math.exp(-3.0 * (velocityRatio / normCutter - 1.0)));
                y_ic = Math.max(0.01, Math.min(0.99, y_ic));

                double compMassInClass = inCompFlows[c] * fracFeed;
                double hCompMass = compMassInClass * y_ic;
                double lCompMass = compMassInClass * (1.0 - y_ic);

                hCompFlows[c] += hCompMass;
                lCompFlows[c] += lCompMass;

                fracHClass += hCompMass;
                fracLClass += lCompMass;
            }

            hSolidFlow += fracHClass;
            lSolidFlow += fracLClass;

            hPsd[i] = fracHClass;
            lPsd[i] = fracLClass;
        }

        // Reconstruct cumulative PSDs
        double cumH = 0;
        double cumL = 0;
        for (int i = 0; i < numClasses; i++) {
            cumH += hPsd[i];
            cumL += lPsd[i];
            hPsd[i] = cumH;
            lPsd[i] = cumL;
        }

        // Normalize PSDs
        if (hSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                hPsd[i] = (hPsd[i] / hSolidFlow) * 100.0;
                if (hPsd[i] > 100.0) hPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) hPsd[i] = 100.0;
        }

        if (lSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                lPsd[i] = (lPsd[i] / lSolidFlow) * 100.0;
                if (lPsd[i] > 100.0) lPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) lPsd[i] = 100.0;
        }

        hProduct.setSolidFlowRate(hSolidFlow);
        hProduct.setPsd(hPsd);
        hProduct.setComponentFlows(hCompFlows);

        lProduct.setSolidFlowRate(lSolidFlow);
        lProduct.setPsd(lPsd);
        lProduct.setComponentFlows(lCompFlows);

        // Water split in jig (water carries lights, but significant fraction goes with hProduct as interstitial)
        double hWater = totalWaterFlow * 0.30;
        double lWater = totalWaterFlow - hWater;

        hProduct.setWaterFlowRate(hWater);
        lProduct.setWaterFlowRate(lWater);
    }
}
