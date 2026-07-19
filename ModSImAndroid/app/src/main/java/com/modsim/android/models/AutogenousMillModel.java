package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Semi-Autogenous/Autogenous Mill Model (SAGM / FAGM)
 * Incorporates impact grinding, self-breakage, and attrition wear.
 * Parameters:
 * 0: Mill diameter (m)
 * 1: Mill length (m)
 * 2: Ball charge volume fraction (e.g. 0.08 for SAG, 0.0 for FAG)
 * 3: Total charge volume fraction (e.g. 0.35)
 * 4: Ore hardness factor (A)
 * 5: Attrition rate constant (K_attr)
 * 6: Residence time MRT (minutes)
 */
public class AutogenousMillModel extends UnitModel {

    public AutogenousMillModel(String id) {
        super(id, "SAGM", 7);
        parameters[0] = 6.0;   // 6m Diameter
        parameters[1] = 3.0;   // 3m Length
        parameters[2] = 0.08;  // 8% ball charge
        parameters[3] = 0.35;  // 35% total charge
        parameters[4] = 1.4;   // Hardness factor
        parameters[5] = 0.05;  // Attrition constant
        parameters[6] = 8.0;   // 8 minutes nominal residence time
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
        double length = parameters[1];
        double jBall = parameters[2];
        double jTotal = parameters[3];
        double aFactor = parameters[4];
        double kAttr = parameters[5];
        double tau = parameters[6];

        if (tau <= 0) tau = 5.0;

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int n = Stream.NUM_SIZE_CLASSES;

        double[] feedPsd = in.getPsd();
        double[] w_in = new double[n];
        for (int i = 0; i < n; i++) {
            double prevVal = (i == 0) ? 0.0 : feedPsd[i - 1];
            w_in[i] = (feedPsd[i] - prevVal) / 100.0;
            if (w_in[i] < 0) w_in[i] = 0;
        }

        // Selection rates combine impact (standard ball-mill like scaled by charge) and attrition
        // For large particles, self-breakage dominates.
        double[] S = new double[n];
        for (int i = 0; i < n; i++) {
            double dp = sizeClasses[i];
            if (dp <= 0) {
                S[i] = 0;
                continue;
            }

            // Impact selection function
            double s_impact = aFactor * Math.pow(dp / 1.0, 1.1) / (1.0 + Math.pow(dp / 40.0, 2.0));

            // Attrition selection (large particles wear down creating fines)
            double s_attr = kAttr * Math.pow(dp / 10.0, 0.5) * (jTotal - jBall);
            if (s_attr < 0) s_attr = 0;

            S[i] = s_impact + s_attr;
        }

        // Breakage distribution B_ij
        // Standard Whiten / Austin breakage formulation
        double[][] B = new double[n][n];
        for (int j = 0; j < n; j++) {
            double dp_j = sizeClasses[j];
            if (dp_j <= 0) continue;

            double sumTemp = 0;
            double[] b_val = new double[n];
            for (int i = j + 1; i < n; i++) {
                double dp_i = sizeClasses[i];
                double ratio = dp_i / dp_j;
                // Attrition and self-breakage produce more extreme fines (bimodal)
                double cumB = 0.5 * Math.pow(ratio, 1.1) + 0.5 * Math.pow(ratio, 3.5);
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

        // Solve population balance sequential solver
        double[] w_out = new double[n];
        for (int i = 0; i < n; i++) {
            double breakageInflow = 0;
            for (int j = 0; j < i; j++) {
                breakageInflow += B[i][j] * S[j] * w_out[j];
            }
            w_out[i] = (w_in[i] + tau * breakageInflow) / (1.0 + tau * S[i]);
            if (w_out[i] < 0) w_out[i] = 0;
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
