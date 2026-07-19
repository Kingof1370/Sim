package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Gyratory Crusher Model (GYRA)
 * Based on Nordberg Process Machinery Reference Manual data.
 * Parameters:
 * 0: Open-side setting (OSS) (mm)
 * 1: Product size factor (usually 0.85 - 0.90)
 * 2: Impact work index (kWh/ton)
 */
public class GyratoryCrusherModel extends UnitModel {

    public GyratoryCrusherModel(String id) {
        super(id, "GYRA", 3);
        parameters[0] = 30.0;  // 30 mm OSS
        parameters[1] = 0.85;  // Product type factor
        parameters[2] = 13.0;  // Impact Work Index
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

        double oss = parameters[0];
        double pt = parameters[1];

        // Ensure parameters are positive
        if (oss <= 0) oss = 10.0;
        if (pt <= 0 || pt >= 1.0) pt = 0.85;

        double[] sizeClasses = Stream.SIZE_CLASSES;
        int n = Stream.NUM_SIZE_CLASSES;

        double un = 1.5;
        double ln = 0.85;

        double uk = Math.pow(Math.log(1.0 / (1.0 - pt)), -1.0 / un);
        double pb = 1.0 - Math.exp(-Math.pow(0.5 / uk, un));
        double lk = 0.5 * Math.pow(Math.log(1.0 / (1.0 - pb)), -1.0 / ln);

        double[] productFraction = new double[n];
        double y1 = 1.0;

        for (int i = 0; i < n; i++) {
            double size_i = sizeClasses[i];
            double ws = 0.0;
            if (i < n - 1) {
                ws = Math.sqrt(size_i * sizeClasses[i + 1]) / oss;
            } else {
                ws = size_i / oss;
            }

            double an, ak;
            if (ws >= 0.5) {
                an = un;
                ak = uk;
            } else {
                an = ln;
                ak = lk;
            }

            double ws1 = Math.pow(ws / ak, an);
            double y = 1.0;
            if (ws1 < 10.0) {
                y = 1.0 - Math.exp(-ws1);
            } else {
                y = 0.0;
            }

            productFraction[i] = y1 - y;
            if (productFraction[i] < 0) productFraction[i] = 0;
            y1 = y;
        }

        // Adjust to make sure product doesn't cross the feed size distribution
        double[] feedPsd = in.getPsd();
        double[] feedFrac = new double[n];
        for (int i = 0; i < n; i++) {
            double prevVal = (i == 0) ? 0.0 : feedPsd[i - 1];
            feedFrac[i] = (feedPsd[i] - prevVal) / 100.0;
            if (feedFrac[i] < 0) feedFrac[i] = 0;
        }

        // Cumulative distributions
        double[] cumFeed = new double[n];
        double[] cumProd = new double[n];
        double runningFeed = 0;
        double runningProd = 0;
        for (int i = 0; i < n; i++) {
            runningFeed += feedFrac[i];
            cumFeed[i] = runningFeed;

            runningProd += productFraction[i];
            cumProd[i] = runningProd;
        }

        double[] cumPrdctAdj = new double[n];
        for (int i = n - 1; i >= 0; i--) {
            if (cumProd[i] < cumFeed[i]) {
                cumPrdctAdj[i] = cumFeed[i];
            } else {
                cumPrdctAdj[i] = cumProd[i];
            }
        }

        // Deaccumulate
        double[] finalFrac = new double[n];
        finalFrac[0] = cumPrdctAdj[0];
        for (int i = 1; i < n; i++) {
            finalFrac[i] = cumPrdctAdj[i] - cumPrdctAdj[i - 1];
            if (finalFrac[i] < 0) finalFrac[i] = 0;
        }

        // Renormalize
        double sum = 0;
        for (int i = 0; i < n; i++) sum += finalFrac[i];
        if (sum > 0) {
            for (int i = 0; i < n; i++) finalFrac[i] /= sum;
        }

        double[] productPsd = new double[n];
        double run = 0;
        for (int i = 0; i < n; i++) {
            run += finalFrac[i];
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
