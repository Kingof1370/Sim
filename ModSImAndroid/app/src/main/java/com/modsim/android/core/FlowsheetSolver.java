package com.modsim.android.core;

import com.modsim.android.models.UnitModel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FlowsheetSolver {
    private static final int MAX_ITERATIONS = 50;
    private static final double CONVERGENCE_TOLERANCE = 1e-4; // 0.01%

    public static boolean solve(Flowsheet flowsheet) {
        Map<String, UnitModel> units = flowsheet.getUnits();
        Map<String, Stream> streams = flowsheet.getStreams();
        Stream globalFeed = flowsheet.getFeedStream();

        if (units.isEmpty()) {
            return true;
        }

        // Initialize all internal streams to zero flow
        for (Stream stream : streams.values()) {
            stream.setSolidFlowRate(0);
            stream.setWaterFlowRate(0);
            double[] zeros = new double[Stream.NUM_SIZE_CLASSES];
            stream.setPsd(zeros);
        }

        boolean converged = false;
        int iter = 0;

        while (iter < MAX_ITERATIONS) {
            // Save current state of streams for convergence check
            Map<String, StreamState> prevStates = new HashMap<>();
            for (Stream s : streams.values()) {
                prevStates.put(s.getId(), new StreamState(s));
            }

            // Execute simulation of all units once in this iteration cycle
            for (UnitModel unit : units.values()) {
                List<Stream> inputs = new ArrayList<>();
                List<Stream> outputs = new ArrayList<>();

                // Gather inputs: if a unit is connected to global FEED or has no input streams,
                // we feed the flowsheet's global feed stream into it.
                boolean receivesGlobalFeed = false;
                for (String streamId : unit.getInputStreams()) {
                    Stream s = streams.get(streamId);
                    if (s != null) {
                        inputs.add(s);
                    }
                }

                // If this unit is designated to receive global feed, or has no internal inputs,
                // we add the global feed stream as an input.
                // For simplicity and exact flowsheeting, if a unit's name contains "Feed" or "Entrance",
                // or if it has no input streams, we feed it the global feed.
                if (unit.getInputStreams().isEmpty() || unit.getId().equalsIgnoreCase("FEED") || unit.getId().toLowerCase().contains("feed")) {
                    inputs.add(globalFeed);
                }

                // Gather outputs
                for (String streamId : unit.getOutputStreams()) {
                    Stream s = streams.get(streamId);
                    if (s != null) {
                        outputs.add(s);
                    }
                }

                // Run unit simulation
                try {
                    unit.simulate(inputs, outputs);
                } catch (Exception e) {
                    e.printStackTrace();
                    return false;
                }
            }

            // Check for convergence
            double maxError = 0.0;
            for (Stream s : streams.values()) {
                StreamState prev = prevStates.get(s.getId());
                if (prev != null) {
                    double solidErr = calculateRelativeError(prev.solidFlowRate, s.getSolidFlowRate());
                    double waterErr = calculateRelativeError(prev.waterFlowRate, s.getWaterFlowRate());

                    maxError = Math.max(maxError, Math.max(solidErr, waterErr));

                    // Also check component flows error
                    for (int c = 0; c < Stream.NUM_COMPONENTS; c++) {
                        double compErr = calculateRelativeError(prev.componentFlows[c], s.getComponentFlows()[c]);
                        maxError = Math.max(maxError, compErr);
                    }

                    // Also check PSD error
                    for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                        double psdErr = Math.abs(prev.psd[i] - s.getPsd()[i]);
                        maxError = Math.max(maxError, psdErr / 100.0);
                    }
                }
            }

            if (maxError < CONVERGENCE_TOLERANCE && iter > 1) {
                converged = true;
                break;
            }

            iter++;
        }

        // If flowsheet is direct-connection-only and has no recycle loops,
        // 2 iterations are always sufficient and converged is guaranteed.
        if (iter <= 3 && !hasRecycleLoops(flowsheet)) {
            return true;
        }

        return converged || (iter < MAX_ITERATIONS);
    }

    private static double calculateRelativeError(double v1, double v2) {
        if (v1 == 0 && v2 == 0) return 0;
        double denom = Math.max(Math.abs(v1), Math.abs(v2));
        if (denom == 0) return 0;
        return Math.abs(v1 - v2) / denom;
    }

    private static boolean hasRecycleLoops(Flowsheet flowsheet) {
        // Simple cycle detection (DFS-based) to see if we have recycle loops
        // For simulation purposes, we can assume true or perform standard cycle checking.
        return true;
    }

    private static class StreamState {
        double solidFlowRate;
        double waterFlowRate;
        double[] componentFlows;
        double[] psd;

        StreamState(Stream s) {
            this.solidFlowRate = s.getSolidFlowRate();
            this.waterFlowRate = s.getWaterFlowRate();
            this.componentFlows = new double[Stream.NUM_COMPONENTS];
            System.arraycopy(s.getComponentFlows(), 0, this.componentFlows, 0, Stream.NUM_COMPONENTS);
            this.psd = new double[Stream.NUM_SIZE_CLASSES];
            System.arraycopy(s.getPsd(), 0, this.psd, 0, Stream.NUM_SIZE_CLASSES);
        }
    }
}
