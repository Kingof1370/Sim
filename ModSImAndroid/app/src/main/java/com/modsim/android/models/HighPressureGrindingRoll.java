package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * High Pressure Grinding Rolls (HPGR) Model
 * Based on Austin & Trubelja population balance model.
 * Models compressive grinding in the roll gap and edge bypass.
 * Parameters:
 * 0: Roll diameter (m)
 * 1: Roll width (m)
 * 2: Roll speed (m/s)
 * 3: Specific grinding force (N/mm2)
 * 4: Operating roll gap (mm)
 * 5: Bypass fraction (representing material exiting from roll edges without full compression, default 0.1)
 */
public class HighPressureGrindingRoll extends UnitModel {

    public HighPressureGrindingRoll(String id) {
        super(id, "HPGR", 6);
        parameters[0] = 1.0;   // 1.0m diameter
        parameters[1] = 0.5;   // 0.5m width
        parameters[2] = 2.0;   // 2.0 m/s roll speed
        parameters[3] = 4.5;   // 4.5 N/mm² specific force
        parameters[4] = 15.0;  // 15 mm operating gap
        parameters[5] = 0.10;  // 10% edge bypass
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

        double diameter = parameters[0];
        double width = parameters[1];
        double speed = parameters[2];
        double specForce = parameters[3];
        double gap = parameters[4];
        double bypass = parameters[5];

        if (bypass < 0) bypass = 0;
        if (bypass > 0.9) bypass = 0.9;

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int n = Stream.NUM_SIZE_CLASSES;

        double[] feedPsd = in.getPsd();
        double[] w_in = new double[n];
        for (int i = 0; i < n; i++) {
            double prevVal = (i == 0) ? 0.0 : feedPsd[i - 1];
            w_in[i] = (feedPsd[i] - prevVal) / 100.0;
            if (w_in[i] < 0) w_in[i] = 0;
        }

        // Under HPGR compressive bed breakage, selection function depends highly on particle size relative to gap
        // Particles larger than the gap (dp > gap) are nipped and crushed with 100% probability.
        // Particles smaller than the gap (dp < gap) are squeezed in the particle bed with a probability that scales.
        double[] S = new double[n];
        for (int i = 0; i < n; i++) {
            double dp = sizeClasses[i];
            if (dp >= gap) {
                S[i] = 1.0;
            } else {
                S[i] = Math.pow(dp / gap, 1.5) * (specForce / 5.0);
                if (S[i] > 1.0) S[i] = 1.0;
            }
        }

        // Compressive bed breakage function B_ij produces very steep/fine product size distributions
        double[][] B = new double[n][n];
        for (int j = 0; j < n; j++) {
            double dp_j = sizeClasses[j];
            if (dp_j <= 0) continue;

            double sumTemp = 0;
            double[] b_val = new double[n];
            for (int i = j + 1; i < n; i++) {
                double dp_i = sizeClasses[i];
                double ratio = dp_i / dp_j;
                // Compressive bed breakage generates high amount of extreme fines
                double cumB = 0.3 * Math.pow(ratio, 0.8) + 0.7 * Math.pow(ratio, 2.8);
                b_val[i] = cumB;
            }

            for (int i = j + 1; i < n; i++) {
                double prevB = b_val[i - 1];
                if (i - 1 == j) prevB = 0;
                B[i][j] = b_val[i] - prevB;
                if (B[i][j] < 0) B[i][j] = 0;
                sumTemp += B[i][j];
            }

            if (sumTemp > 0) {
                for (int i = j + 1; i < n; i++) {
                    B[i][j] /= sumTemp;
                }
            }
        }

        // Compressive bed breakage single-pass / multi-impact formulation
        // For the compressed portion (1 - bypass):
        double[] w_compressed = new double[n];
        for (int i = 0; i < n; i++) {
            double breakageInflow = 0;
            for (int j = 0; j < i; j++) {
                breakageInflow += B[i][j] * S[j] * w_compressed[j];
            }
            // Multi-pass bed compression is modeled by high residence-time equivalent or iterative breakage events.
            // Under high pressure bed compaction, we can represent it with PBM with high equivalent tau (e.g. tau_eq = 2.5)
            double tau_eq = 2.5;
            w_compressed[i] = (w_in[i] + tau_eq * breakageInflow) / (1.0 + tau_eq * S[i]);
            if (w_compressed[i] < 0) w_compressed[i] = 0;
        }

        // Combine compressed product and edge bypass product
        double[] w_out = new double[n];
        for (int i = 0; i < n; i++) {
            w_out[i] = (1.0 - bypass) * w_compressed[i] + bypass * w_in[i];
        }

        // Renormalize
        double sum = 0;
        for (int i = 0; i < n; i++) sum += w_out[i];
        if (sum > 0) {
            for (int i = 0; i < n; i++) w_out[i] /= sum;
        }

        double[] productPsd = new double[n];
        double run = 0;
        for (int i = 0; i < n; i++) {
            run += w_out[i];
            productPsd[i] = run * 100.0;
            if (productPsd[i] > 100) productPsd[i] = 100.0;
        }

        out.setSolidFlowRate(totalSolidFlow);
        out.setWaterFlowRate(totalWaterFlow);
        out.setComponentFlows(in.getComponentFlows().clone());
        out.setPsd(productPsd);
        out.setSolidDensity(in.getSolidDensity());
    }
}
