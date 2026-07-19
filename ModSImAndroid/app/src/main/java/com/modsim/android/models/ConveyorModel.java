package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Conveyor Model (CONV)
 * Parameters:
 * 0: Width of the belt (mm)
 * 1: Freeboard (mm)
 * 2: Idler trough angle (degrees)
 * 3: Belt speed (m/s)
 * 4: Angle of repose (degrees)
 * 5: Bulk density (t/m³)
 */
public class ConveyorModel extends UnitModel {

    public ConveyorModel(String id) {
        super(id, "CONV", 6);
        // Default parameters
        parameters[0] = 800; // Width
        parameters[1] = 50;  // Freeboard
        parameters[2] = 30;  // Trough angle
        parameters[3] = 1.5; // Belt speed
        parameters[4] = 35;  // Repose angle
        parameters[5] = 1.6; // Bulk density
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

        // Blend all input streams
        double totalSolidFlow = 0;
        double totalWaterFlow = 0;
        double weightedDensitySum = 0;
        double[] blendedPsd = new double[Stream.NUM_SIZE_CLASSES];
        double[] blendedCompFlows = new double[Stream.NUM_COMPONENTS];

        for (Stream in : inputs) {
            double sf = in.getSolidFlowRate();
            totalSolidFlow += sf;
            totalWaterFlow += in.getWaterFlowRate();
            weightedDensitySum += in.getSolidDensity() * sf;

            double[] psd = in.getPsd();
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                blendedPsd[i] += psd[i] * sf;
            }

            double[] compFlows = in.getComponentFlows();
            for (int c = 0; c < Stream.NUM_COMPONENTS; c++) {
                blendedCompFlows[c] += compFlows[c];
            }
        }

        double blendedDensity = totalSolidFlow > 0 ? weightedDensitySum / totalSolidFlow : 2.7;
        if (totalSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                blendedPsd[i] /= totalSolidFlow;
            }
        } else {
            // Default flat PSD
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                blendedPsd[i] = 100.0;
            }
        }

        out.setSolidFlowRate(totalSolidFlow);
        out.setWaterFlowRate(totalWaterFlow);
        out.setComponentFlows(blendedCompFlows);
        out.setPsd(blendedPsd);

        // Calculate maximum capacity of the belt
        double widthM = parameters[0] / 1000.0;
        double freeboardM = parameters[1] / 1000.0;
        double betaRad = Math.toRadians(parameters[2]);
        double alphaRad = Math.toRadians(parameters[4]);
        double speed = parameters[3];
        double bulkDensity = parameters[5];

        // Troughed belt area simplified estimation:
        double edgeWidth = (widthM - 2.0 * freeboardM) / 3.0; // Assume 3 equal parts
        double b = edgeWidth; // Base part
        double c = edgeWidth; // Wing parts
        double troughArea = b * c * Math.sin(betaRad) + 0.5 * c * c * Math.sin(betaRad) * Math.cos(betaRad);

        // Surcharge area of surcharge pile with repose alpha
        double topWidth = b + 2.0 * c * Math.cos(betaRad);
        double surchargeArea = 0.25 * topWidth * topWidth * Math.tan(alphaRad);

        double totalArea = troughArea + surchargeArea;
        double capacityTh = totalArea * bulkDensity * speed * 3600.0; // t/h
    }
}
