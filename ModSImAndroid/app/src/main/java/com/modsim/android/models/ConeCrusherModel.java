package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Whiten Model for Cone Crushers (CRSH & SHHD)
 * Applicable to Symons Standard and Short Head cone crushers.
 * Parameters:
 * 0: Closed-side setting (CSS) (mm)
 * 1: KK (Proportion of fines produced during breakage, usually 0.1 to 0.4)
 * 2: Impact work index of the material (kWh/t)
 * 3: Factor for classification parameter k1
 * 4: Factor for classification parameter k2
 * 5: Crusher Type (0: Symons Standard, 1: Short Head)
 */
public class ConeCrusherModel extends UnitModel {

    public ConeCrusherModel(String id) {
        super(id, "CRSH", 6);
        parameters[0] = 12.0;  // 12 mm CSS
        parameters[1] = 0.25;  // KK = 0.25
        parameters[2] = 12.0;  // Wi = 12 kWh/t
        parameters[3] = 1.7;   // k1 factor
        parameters[4] = 0.85;  // k2 factor
        parameters[5] = 0.0;   // Standard Symons (0.0), Short Head (1.0)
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

        double css = parameters[0];
        double kk = parameters[1];
        double k1_factor = parameters[3];
        double k2_factor = parameters[4];
        double type = parameters[5];

        double k1 = k1_factor * css;
        double k2 = k2_factor * css;
        double k3 = 1.0;
        double n = 4.5;
        double m = 0.5;

        if (type > 0.5) { // Short Head settings
            k2 = k2_factor * css + 4.826; // offset from Karra's model
            k3 = 2.0;
            n = 2.475;
            m = 0.518;
        }

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int numClasses = Stream.NUM_SIZE_CLASSES;

        // feed fraction array
        double[] feedPsd = in.getPsd();
        double[] f = new double[numClasses];
        for (int i = 0; i < numClasses; i++) {
            double prevVal = (i == 0) ? 0.0 : feedPsd[i - 1];
            f[i] = (feedPsd[i] - prevVal) / 100.0;
            if (f[i] < 0) f[i] = 0;
        }

        double[] out1 = new double[numClasses]; // final product
        double[] out2 = new double[numClasses]; // recycle internal flow

        // Whiten's recursive crushing zone formulation:
        // C_i classification: C_i = 1.0 - ((x_i - K2)/(K1 - K2))^K3
        for (int i = 0; i < numClasses; i++) {
            double size_i = sizeClasses[i];
            double c = 1.0;
            if (size_i < k2) {
                if (k1 > k2) {
                    c = 1.0 - Math.pow((size_i - k2) / (k1 - k2), k3);
                } else {
                    c = 1.0;
                }
            }
            if (size_i < k1) {
                c = 0.0;
            }
            if (c < 0) c = 0;
            if (c > 1.0) c = 1.0;

            double ws1 = 0.0;
            double ws = sizeClasses[0];
            if (i < numClasses - 1) {
                ws1 = Math.sqrt(size_i * sizeClasses[i + 1]);
            }
            if (i > 0) {
                ws = Math.sqrt(sizeClasses[i - 1] * size_i);
            }

            double w = f[i];
            for (int l = 0; l < i; l++) {
                double size_l = sizeClasses[l];
                if (size_l > 0) {
                    double b1 = (1.0 - kk) * Math.pow(ws1 / size_l, n) + kk * Math.pow(ws1 / size_l, m);
                    double b = (1.0 - kk) * Math.pow(ws / size_l, n) + kk * Math.pow(ws / size_l, m) - b1;
                    if (b < 0) b = 0;
                    w += b * out2[l];
                }
            }

            double bii = 1.0 - (1.0 - kk) * Math.pow(ws1 / size_i, n) - kk * Math.pow(ws1 / size_i, m);
            if (bii < 0) bii = 0;

            double denominator = 1.0 - bii * c;
            if (denominator < 1e-6) denominator = 1e-6;

            w = w / denominator;
            out2[i] = w * c;
            out1[i] = w * (1.0 - c);
            if (out1[i] < 0) out1[i] = 0;
        }

        // Reconstruct PSD
        double[] productPsd = new double[numClasses];
        double sum = 0;
        for (int i = 0; i < numClasses; i++) sum += out1[i];
        if (sum > 0) {
            for (int i = 0; i < numClasses; i++) out1[i] /= sum;
        }

        double run = 0;
        for (int i = 0; i < numClasses; i++) {
            run += out1[i];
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
