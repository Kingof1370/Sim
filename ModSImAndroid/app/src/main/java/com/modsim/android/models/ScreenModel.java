package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.List;

/**
 * Traditional Screen Model (CSCR)
 * Parameters:
 * 0: Mesh size (mm)
 * 1: Open area (%)
 * 2: Angle of inclination (degrees)
 * 3: Aperture shape (1=square, 2=rectangular, 3=round)
 * 4: Moisture on oversize (%)
 * 5: Water spray (m³/h)
 */
public class ScreenModel extends UnitModel {

    public ScreenModel(String id) {
        super(id, "CSCR", 6);
        // Default parameters
        parameters[0] = 12.0; // 12 mm mesh
        parameters[1] = 60.0; // 60% open area
        parameters[2] = 15.0; // 15 degrees inclination
        parameters[3] = 1.0;  // Square aperture
        parameters[4] = 5.0;  // 5% surface moisture on oversize
        parameters[5] = 0.0;  // No water sprays by default
    }

    @Override
    public void simulate(List<Stream> inputs, List<Stream> outputs) {
        if (outputs.size() < 2) return;
        Stream oversize = outputs.get(0);
        Stream undersize = outputs.get(1);

        if (inputs.isEmpty()) {
            oversize.setSolidFlowRate(0);
            oversize.setWaterFlowRate(0);
            undersize.setSolidFlowRate(0);
            undersize.setWaterFlowRate(0);
            return;
        }

        Stream in = inputs.get(0);
        double totalSolidFlow = in.getSolidFlowRate();
        double totalWaterFlow = in.getWaterFlowRate() + parameters[5]; // Include water sprays

        double[] feedPsd = in.getPsd();
        double[] oversizePsd = new double[Stream.NUM_SIZE_CLASSES];
        double[] undersizePsd = new double[Stream.NUM_SIZE_CLASSES];

        double h = parameters[0]; // mesh size
        double thetaRad = Math.toRadians(parameters[2]);
        double shape = parameters[3];

        // Effective separation cut size d50
        double d50 = h * Math.cos(thetaRad);
        if (shape == 2.0) {
            d50 *= 1.15; // rectangular apertures allow slightly larger particles
        } else if (shape == 3.0) {
            d50 *= 0.82; // round apertures retain more
        }

        double b = 4.0; // Screen sharpness index

        double oversizeSolidFlow = 0;
        double undersizeSolidFlow = 0;

        // Calculate partition for each size class
        double[] sizeClasses = Stream.SIZE_CLASSES;

        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            double dp = sizeClasses[i];

            // Partition coefficient: fraction of this size class reporting to OVERSIZE
            double E_i;
            if (dp == 0) {
                E_i = 0.0;
            } else {
                E_i = 1.0 - Math.exp(-0.693 * Math.pow(dp / d50, b));
            }
            E_i = Math.max(0.0, Math.min(1.0, E_i));

            double prevFeedPassing = (i == 0) ? 0.0 : feedPsd[i - 1];
            double fracFeed = (feedPsd[i] - prevFeedPassing) / 100.0;
            if (fracFeed < 0) fracFeed = 0;

            double fracOversize = fracFeed * E_i;
            double fracUndersize = fracFeed * (1.0 - E_i);

            oversizeSolidFlow += fracOversize * totalSolidFlow;
            undersizeSolidFlow += fracUndersize * totalSolidFlow;

            oversizePsd[i] = fracOversize * totalSolidFlow;
            undersizePsd[i] = fracUndersize * totalSolidFlow;
        }

        // Reconstruct cumulative PSDs for oversize and undersize
        double cumOversize = 0;
        double cumUndersize = 0;
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            cumOversize += oversizePsd[i];
            cumUndersize += undersizePsd[i];
            oversizePsd[i] = cumOversize;
            undersizePsd[i] = cumUndersize;
        }

        // Normalize PSDs to percentage (0 - 100)
        if (oversizeSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                oversizePsd[i] = (oversizePsd[i] / oversizeSolidFlow) * 100.0;
                if (oversizePsd[i] > 100.0) oversizePsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) oversizePsd[i] = 100.0;
        }

        if (undersizeSolidFlow > 0) {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                undersizePsd[i] = (undersizePsd[i] / undersizeSolidFlow) * 100.0;
                if (undersizePsd[i] > 100.0) undersizePsd[i] = 100.0;
            }
        } else {
            for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) undersizePsd[i] = 100.0;
        }

        oversize.setSolidFlowRate(oversizeSolidFlow);
        oversize.setPsd(oversizePsd);

        undersize.setSolidFlowRate(undersizeSolidFlow);
        undersize.setPsd(undersizePsd);

        // Distribute multi-component mineral mass flows
        double[] inCompFlows = in.getComponentFlows();
        double[] overCompFlows = new double[Stream.NUM_COMPONENTS];
        double[] underCompFlows = new double[Stream.NUM_COMPONENTS];

        double overFrac = (totalSolidFlow > 0) ? (oversizeSolidFlow / totalSolidFlow) : 0.5;
        for (int c = 0; c < Stream.NUM_COMPONENTS; c++) {
            overCompFlows[c] = inCompFlows[c] * overFrac;
            underCompFlows[c] = inCompFlows[c] * (1.0 - overFrac);
        }
        oversize.setComponentFlows(overCompFlows);
        undersize.setComponentFlows(underCompFlows);

        // Water distribution:
        double moisturePct = parameters[4];
        double oversizeWaterFlow = 0;
        if (moisturePct > 0 && moisturePct < 100) {
            oversizeWaterFlow = oversizeSolidFlow * (moisturePct / (100.0 - moisturePct));
        }

        oversizeWaterFlow = Math.min(oversizeWaterFlow, totalWaterFlow);
        double undersizeWaterFlow = totalWaterFlow - oversizeWaterFlow;

        oversize.setWaterFlowRate(oversizeWaterFlow);
        undersize.setWaterFlowRate(undersizeWaterFlow);
    }
}
