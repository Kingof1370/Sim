package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Grinding Mill Model (MILL)
 * Solves the continuous Population Balance Model (PBM) for a perfectly-mixed mill.
 * Parameters:
 * 0: Mill length (m)
 * 1: Mill diameter (m)
 * 2: Work index of ore (kWh/ton)
 * 3: Critical speed (%)
 * 4: Filling volume (%)
 * 5: Residence time scale (minutes, internal parameter fallback)
 */
public class MillModel extends UnitModel {

    public MillModel(String id) {
        super(id, "MILL", 6);
        // Default parameters
        parameters[0] = 4.5;  // Length 4.5m
        parameters[1] = 4.0;  // Diameter 4.0m
        parameters[2] = 13.0; // Ore work index 13 kWh/t
        parameters[3] = 75.0; // 75% critical speed
        parameters[4] = 35.0; // 35% ball filling
        parameters[5] = 5.0;  // 5 minutes nominal residence time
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

        double length = parameters[0];
        double diameter = parameters[1];
        double wi = parameters[2];
        double speed = parameters[3] / 100.0;
        double filling = parameters[4] / 100.0;

        // Calculate residence time tau (minutes)
        // Mill volume
        double millVol = Math.PI * (diameter * diameter / 4.0) * length; // m³
        double holdUpVol = millVol * filling * 0.4; // assume active void volume for slurry

        // Feed volumetric flow m³/h
        double feedSlurryVolFlow = (solidDensity > 0 ? totalSolidFlow / solidDensity : 0) + totalWaterFlow; // m³/h

        double tau = 5.0; // nominal 5 minutes
        if (feedSlurryVolFlow > 0) {
            tau = (holdUpVol / feedSlurryVolFlow) * 60.0; // convert to minutes
        }
        // Bounds for tau
        tau = Math.max(0.1, Math.min(120.0, tau));

        double[] feedPsd = in.getPsd();
        double[] sizeClasses = Stream.SIZE_CLASSES;

        // Convert cumulative feed PSD to fractional mass fractions w_in
        double[] w_in = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double prevVal = (i == 0) ? 0.0 : feedPsd[i - 1];
            w_in[i] = (feedPsd[i] - prevVal) / 100.0;
            if (w_in[i] < 0) w_in[i] = 0;
        }

        // Define specific rate of breakage S_i (selection function, unit: min^-1)
        // S_i = S_max * (dp / d_max)^alpha * exp(-beta * dp / d_max)
        double[] S = new double[Stream.NUM_SIZE_CLASSES];
        double S_max = 0.5 * speed * (filling / 0.35); // scale selection rate with speed & filling
        double d_max = 5.0; // peak breakage rate at 5.0 mm
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i];
            if (dp == 0) {
                S[i] = 0;
            } else {
                double ratio = dp / d_max;
                S[i] = S_max * Math.pow(ratio, 1.2) * Math.exp(-ratio);
            }
        }

        // Define cumulative breakage function B_{i,j}
        // Mass fraction of broken size class j reporting to size class i (i > j)
        // B(x, y) = 0.5 * (x/y)^1.5 + 0.5 * (x/y)^3.0
        double[][] B = new double[Stream.NUM_SIZE_CLASSES][Stream.NUM_SIZE_CLASSES];
        for (int j = 0; j < Stream.NUM_SIZE_CLASSES; j++) {
            double dp_j = sizeClasses[j];
            if (dp_j <= 0) continue;

            double sumTemp = 0;
            double[] b_val = new double[Stream.NUM_SIZE_CLASSES];

            for (int i = j + 1; i < Stream.NUM_SIZE_CLASSES; i++) {
                double dp_i = sizeClasses[i];
                double ratio = dp_i / dp_j;
                double cumB = 0.6 * Math.pow(ratio, 1.0) + 0.4 * Math.pow(ratio, 2.5);
                b_val[i] = cumB;
            }

            // Fractional B_ij is difference
            for (int i = j + 1; i < Stream.NUM_SIZE_CLASSES; i++) {
                double prevB = b_val[i - 1];
                if (i - 1 == j) prevB = 0;
                B[i][j] = b_val[i] - prevB;
                if (B[i][j] < 0) B[i][j] = 0;
                sumTemp += B[i][j];
            }
            // Normalize breakage products for class j
            if (sumTemp > 0) {
                for (int i = j + 1; i < Stream.NUM_SIZE_CLASSES; i++) {
                    B[i][j] /= sumTemp;
                }
            }
        }

        // Solve the perfectly-mixed grinding mill equation sequentially:
        // w_out_i = (w_in_i + tau * Sum_{j=1}^{i-1} (B_ij * S_j * w_out_j)) / (1 + tau * S_i)
        double[] w_out = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double breakageInflow = 0;
            for (int j = 0; j < i; j++) {
                breakageInflow += B[i][j] * S[j] * w_out[j];
            }
            w_out[i] = (w_in[i] + tau * breakageInflow) / (1.0 + tau * S[i]);
            if (w_out[i] < 0) w_out[i] = 0;
        }

        // Normalize w_out so that sum is exactly 1.0
        double sumSlurry = 0;
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) sumSlurry += w_out[i];
        if (sumSlurry > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) w_out[i] /= sumSlurry;
        }

        // Reconstruct cumulative PSD for output stream
        double[] productPsd = new double[Stream.NUM_SIZE_CLASSES];
        double runningSum = 0;
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            runningSum += w_out[i];
            productPsd[i] = runningSum * 100.0;
            if (productPsd[i] > 100.0) productPsd[i] = 100.0;
        }

        out.setSolidFlowRate(totalSolidFlow);
        out.setWaterFlowRate(totalWaterFlow);
        out.setSolidDensity(solidDensity);
        out.setPsd(productPsd);
    }
}
