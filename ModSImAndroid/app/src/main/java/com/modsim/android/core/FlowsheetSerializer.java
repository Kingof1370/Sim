package com.modsim.android.core;

import com.modsim.android.models.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Map;

/**
 * FlowsheetSerializer
 * Serializes and deserializes the entire Simulation Flowsheet (including units, parameters,
 * stream connections, canvas layout coordinates, and feed stream data) to/from JSON.
 * Replicates the file saving/loading capability of original ModSIm's jobs (.PAK / .SCD).
 */
public class FlowsheetSerializer {

    public static String serialize(Flowsheet flowsheet) {
        try {
            JSONObject root = new JSONObject();

            // 1. Serialize Feed Stream
            Stream feed = flowsheet.getFeedStream();
            JSONObject feedJson = new JSONObject();
            feedJson.put("id", feed.getId());
            feedJson.put("solidFlow", feed.getSolidFlowRate());
            feedJson.put("waterFlow", feed.getWaterFlowRate());

            JSONArray compJson = new JSONArray();
            for (double val : feed.getComponentFlows()) {
                compJson.put(val);
            }
            feedJson.put("componentFlows", compJson);

            JSONArray psdJson = new JSONArray();
            for (double val : feed.getPsd()) {
                psdJson.put(val);
            }
            feedJson.put("psd", psdJson);

            root.put("feedStream", feedJson);

            // 2. Serialize Units
            JSONArray unitsArray = new JSONArray();
            for (UnitModel unit : flowsheet.getUnits().values()) {
                JSONObject unitJson = new JSONObject();
                unitJson.put("id", unit.getId());
                unitJson.put("type", unit.getType());

                // Canvas coordinates
                unitJson.put("x", unit.getX());
                unitJson.put("y", unit.getY());

                // Parameters
                JSONArray paramsArray = new JSONArray();
                for (double param : unit.getParameters()) {
                    paramsArray.put(param);
                }
                unitJson.put("parameters", paramsArray);

                unitsArray.put(unitJson);
            }
            root.put("units", unitsArray);

            // 3. Serialize Streams
            JSONArray streamsArray = new JSONArray();
            for (Stream stream : flowsheet.getStreams().values()) {
                JSONObject streamJson = new JSONObject();
                streamJson.put("id", stream.getId());
                streamJson.put("source", stream.getSourceUnitId() != null ? stream.getSourceUnitId() : "");
                streamJson.put("dest", stream.getDestUnitId() != null ? stream.getDestUnitId() : "");
                streamsArray.put(streamJson);
            }
            root.put("streams", streamsArray);

            return root.toString(4); // Indented JSON String
        } catch (Exception e) {
            e.printStackTrace();
            return "";
        }
    }

    public static Flowsheet deserialize(String jsonStr) {
        try {
            JSONObject root = new JSONObject(jsonStr);
            Flowsheet flowsheet = new Flowsheet();

            // 1. Deserialize Feed Stream
            if (root.has("feedStream")) {
                JSONObject feedJson = root.getJSONObject("feedStream");
                double solidFlow = feedJson.optDouble("solidFlow", 100.0);
                double waterFlow = feedJson.optDouble("waterFlow", 150.0);

                double[] compFlows = new double[Stream.NUM_COMPONENTS];
                if (feedJson.has("componentFlows")) {
                    JSONArray compArray = feedJson.getJSONArray("componentFlows");
                    for (int i = 0; i < Math.min(compArray.length(), Stream.NUM_COMPONENTS); i++) {
                        compFlows[i] = compArray.getDouble(i);
                    }
                } else {
                    compFlows[0] = solidFlow * 0.05;
                    compFlows[1] = solidFlow * 0.10;
                    compFlows[2] = solidFlow * 0.85;
                }

                double[] psd = new double[Stream.NUM_SIZE_CLASSES];
                if (feedJson.has("psd")) {
                    JSONArray psdArray = feedJson.getJSONArray("psd");
                    for (int i = 0; i < Math.min(psdArray.length(), Stream.NUM_SIZE_CLASSES); i++) {
                        psd[i] = psdArray.getDouble(i);
                    }
                } else {
                    for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
                        psd[i] = 100.0 * Math.pow(Stream.SIZE_CLASSES[i] / 50.0, 0.5);
                        if (psd[i] > 100.0) psd[i] = 100.0;
                    }
                }

                Stream feed = new Stream("FEED", solidFlow, waterFlow, compFlows, psd);
                flowsheet.setFeedStream(feed);
            }

            // 2. Deserialize Units
            if (root.has("units")) {
                JSONArray unitsArray = root.getJSONArray("units");
                for (int i = 0; i < unitsArray.length(); i++) {
                    JSONObject unitJson = unitsArray.getJSONObject(i);
                    String id = unitJson.getString("id");
                    String type = unitJson.getString("type");
                    float x = (float) unitJson.optDouble("x", 100.0);
                    float y = (float) unitJson.optDouble("y", 100.0);

                    // Reconstruct specific class based on code type
                    UnitModel unit = createUnitInstance(type, id);
                    if (unit != null) {
                        unit.setX(x);
                        unit.setY(y);

                        if (unitJson.has("parameters")) {
                            JSONArray paramsArray = unitJson.getJSONArray("parameters");
                            double[] params = unit.getParameters();
                            for (int p = 0; p < Math.min(paramsArray.length(), params.length); p++) {
                                params[p] = paramsArray.getDouble(p);
                            }
                            unit.setParameters(params);
                        }
                        flowsheet.addUnit(unit);
                    }
                }
            }

            // 3. Deserialize Streams
            if (root.has("streams")) {
                JSONArray streamsArray = root.getJSONArray("streams");
                for (int i = 0; i < streamsArray.length(); i++) {
                    JSONObject streamJson = streamsArray.getJSONObject(i);
                    String id = streamJson.getString("id");
                    String source = streamJson.optString("source", "");
                    String dest = streamJson.optString("dest", "");

                    Stream stream = new Stream(id);
                    if (!source.isEmpty()) stream.setSourceUnitId(source);
                    if (!dest.isEmpty()) stream.setDestUnitId(dest);

                    flowsheet.addStream(stream);
                }
            }

            return flowsheet;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static UnitModel createUnitInstance(String type, String id) {
        switch (type.toUpperCase()) {
            case "CONV":
                return new ConveyorModel(id);
            case "CSCR":
                return new ScreenModel(id);
            case "DMCY":
                return new DenseMediumCyclone(id);
            case "ELUT":
                return new ElutriatorModel(id);
            case "FLTN":
                return new FlotationModel(id);
            case "MILL":
                return new MillModel(id);
            case "WICY":
                return new CycloneModel(id);
            case "EMJC":
                return new CrusherModel(id);
            case "GYRA":
                return new GyratoryCrusherModel(id);
            case "CRSH":
                return new ConeCrusherModel(id);
            case "SAGM":
                return new AutogenousMillModel(id);
            case "HPGR":
                return new HighPressureGrindingRoll(id);
            case "SPIR":
                return new SpiralModel(id);
            case "SJIG":
                return new JigModel(id);
            default:
                return new ConveyorModel(id); // default fallback
        }
    }
}
