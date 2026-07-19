package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Spiral Concentrator Model (SPIR)
 * Based on King, Juckes and Stirling's experimental spiral separation model.
 * Separates heavy minerals (Valuable, Pyrite) from light gangue (Quartz) using centrifugal forces and settling.
 * Parameters:
 * 0: Relative position of outer splitter (0.0 - 1.0, default 0.35)
 * 1: Relative position of inner splitter (0.0 - 1.0, default 0.15)
 * 2: Number of parallel spirals (default 1.0)
 */
public class SpiralModel extends UnitModel {

    public SpiralModel(String id) {
        super(id, "SPIR", 3);
        parameters[0] = 0.35; // 35% splitter outer position
        parameters[1] = 0.15; // 15% splitter inner position
        parameters[2] = 1.0;  // 1 parallel spiral
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream concentrate = outputs.get(0); // Heavies (interior path)
        Stream tailings = outputs.get(1);    // Lights (exterior path)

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

        double outerSplitter = parameters[0];
        double innerSplitter = parameters[1];

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;
        int numComps = Stream.NUM_COMPONENTS;

        double[] inCompFlows = in.getComponentFlows();
        double[] concCompFlows = new double[numComps];
        double[] tailCompFlows = new double[numComps];

        double[] feedPsd = in.getPsd();
        double[] concPsd = new double[numClasses];
        double[] tailPsd = new double[numClasses];

        double concSolidFlow = 0;
        double tailSolidFlow = 0;

        double[] densities = in.getComponentDensities();

        // King's Spiral partition logic:
        // Recovery of a particle to the heavy concentrate depends on its density and size (settling velocity Vt).
        // Larger, heavier particles report strongly to inner concentrate.
        // Finer, lighter particles report to outer tailings.
        for (int i = 0; i < numClasses; i++) {
            double dp = sizeClasses[i];
            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracConcClass = 0;
            double fracTailClass = 0;

            for (int c = 0; c < numComps; c++) {
                double rho_c = densities[c];

                // Approximate settling/stratification probability
                double Vt = 6.0 * Math.pow(dp, 1.0) * Math.sqrt(rho_c - 1.0);

                // Partition function: higher outer splitter increases recovery to concentrate
                double cutVelocity = 8.0 * (1.0 - outerSplitter);
                if (cutVelocity <= 0) cutVelocity = 1.0;

                double y_ic = 1.0 / (1.0 + Math.exp(-1.8 * (Vt / cutVelocity - 1.0)));
                y_ic = Math.max(0.02, Math.min(0.98, y_ic));

                double compMassInClass = inCompFlows[c] * fracFeed;
                double concCompMass = compMassInClass * y_ic;
                double tailCompMass = compMassInClass * (1.0 - y_ic);

                concCompFlows[c] += concCompMass;
                tailCompFlows[c] += tailCompMass;

                fracConcClass += concCompMass;
                fracTailClass += tailCompMass;
            }

            concSolidFlow += fracConcClass;
            tailSolidFlow += fracTailClass;

            concPsd[i] = fracConcClass;
            tailPsd[i] = fracTailClass;
        }

        // Reconstruct cumulative PSDs
        double cumConc = 0;
        double cumTail = 0;
        for (int i = 0; i < numClasses; i++) {
            cumConc += concPsd[i];
            cumTail += tailPsd[i];
            concPsd[i] = cumConc;
            tailPsd[i] = cumTail;
        }

        // Normalize PSDs
        if (concSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                concPsd[i] = (concPsd[i] / concSolidFlow) * 100.0;
                if (concPsd[i] > 100.0) concPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) concPsd[i] = 100.0;
        }

        if (tailSolidFlow > 0) {
            for (int i = 0; i < numClasses; i++) {
                tailPsd[i] = (tailPsd[i] / tailSolidFlow) * 100.0;
                if (tailPsd[i] > 100.0) tailPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < numClasses; i++) tailPsd[i] = 100.0;
        }

        concentrate.setSolidFlowRate(concSolidFlow);
        concentrate.setPsd(concPsd);
        concentrate.setComponentFlows(concCompFlows);

        tailings.setSolidFlowRate(tailSolidFlow);
        tailings.setPsd(tailPsd);
        tailings.setComponentFlows(tailCompFlows);

        // Water distribution: lighter particles and outer splitter influence water split
        double waterFractionToConcentrate = innerSplitter * 0.8 + 0.1;
        waterFractionToConcentrate = Math.max(0.05, Math.min(0.9, waterFractionToConcentrate));

        double concWater = totalWaterFlow * waterFractionToConcentrate;
        double tailWater = totalWaterFlow - concWater;

        concentrate.setWaterFlowRate(concWater);
        tailings.setWaterFlowRate(tailWater);
    }
}
