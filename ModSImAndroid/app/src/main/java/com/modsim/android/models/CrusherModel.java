package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Empirical Model for Jaw and Gyratory Crushers (EMJC)
 * Parameters:
 * 0: Crusher gap (mm)
 * 1: rmax (maximum relative size ratio dpmax/GAP)
 * 2: Coefficient m (breakage distribution slope)
 * 3: Impact work index (kWh/ton)
 */
public class CrusherModel extends UnitModel {

    public CrusherModel(String id) {
        super(id, "EMJC", 4);
        // Default parameters
        parameters[0] = 25.0;  // 25 mm gap
        parameters[1] = 1.2;   // rmax = 1.2
        parameters[2] = 0.85;  // m = 0.85
        parameters[3] = 12.0;  // Wi = 12 kWh/t
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.isEmpty()) return;
        Stream out = outputs.get(0);

        if (inputs.isEmpty()) {
            out.setSolidFlowRate(0);
            out.setWaterFlowRate(0);
            return;
        }

        Stream in = inputs.get(0);
        double totalSolidFlow = in.getSolidFlowRate();
        double totalWaterFlow = in.getWaterFlowRate();
        double solidDensity = in.getSolidDensity();

        double gap = parameters[0];
        double rmax = parameters[1];
        double m = parameters[2];

        double[] feedPsd = in.getPsd();
        double[] productMass = new double[Stream.NUM_SIZE_CLASSES];
        double[] sizeClasses = Stream.SIZE_CLASSES;

        // Step 1: Compute feed mass in each size class
        double[] feedMassFrac = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double prevVal = (i == 0) ? 0.0 : feedPsd[i - 1];
            feedMassFrac[i] = (feedPsd[i] - prevVal) / 100.0;
            if (feedMassFrac[i] < 0) feedMassFrac[i] = 0;
        }

        // Step 2: Breakage process
        // In EMJC, material larger than gap is broken. Material smaller passes through.
        // Product mass consists of uncrushed feed + crushed products.
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i];
            double massInClass = feedMassFrac[i] * totalSolidFlow;

            if (dp <= gap) {
                // Passes straight through
                productMass[i] += massInClass;
            } else {
                // Crushed! The mass is distributed into smaller classes.
                // We distribute among size classes where dp_j <= gap.
                double totalDistributed = 0.0;
                double maxD = gap * rmax;

                // Find how many classes are <= gap
                int numFinesClasses = 0;
                for (int j = 0; j < Stream.NUM_SIZE_CLASSES; j++) {
                    if (sizeClasses[j] <= gap) {
                        numFinesClasses++;
                    }
                }

                if (numFinesClasses == 0) {
                    // Fallback to class 0
                    productMass[0] += massInClass;
                    continue;
                }

                // Breakage function: B(r) = (r / rmax)^m
                // r = dp / GAP
                // We normalize so that sum of fragments is exactly equal to broken mass.
                double[] B_val = new double[numFinesClasses];
                double sumB = 0;
                for (int j = 0; j < numFinesClasses; j++) {
                    double r_j = sizeClasses[j] / gap;
                    B_val[j] = Math.pow(r_j / rmax, m);
                    if (B_val[j] > 1.0) B_val[j] = 1.0;
                }

                // Fractional breakage to each size class j
                for (int j = 0; j < numFinesClasses; j++) {
                    double prevB = (j == 0) ? 0.0 : B_val[j - 1];
                    double fraction = B_val[j] - prevB;
                    if (fraction < 0) fraction = 0;
                    productMass[j] += fraction * massInClass;
                    totalDistributed += fraction * massInClass;
                }

                // If some mass is left over due to normalization, add to highest class under gap
                double diff = massInClass - totalDistributed;
                if (diff > 0) {
                    productMass[numFinesClasses - 1] += diff;
                }
            }
        }

        // Step 3: Reconstruct cumulative PSD for the output
        double[] productPsd = new double[Stream.NUM_SIZE_CLASSES];
        double runningSum = 0;
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            runningSum += productMass[i];
            productPsd[i] = runningSum;
        }

        // Normalize cumulative PSD to percentage
        if (totalSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                productPsd[i] = (productPsd[i] / totalSolidFlow) * 100.0;
                if (productPsd[i] > 100.0) productPsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) productPsd[i] = 100.0;
        }

        out.setSolidFlowRate(totalSolidFlow);
        out.setWaterFlowRate(totalWaterFlow);
        out.setSolidDensity(solidDensity);
        out.setPsd(productPsd);
    }
}
