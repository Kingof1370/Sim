package com.modsim.android.core;

import com.modsim.android.models.UnitModel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Flowsheet {
    private Map<String, UnitModel> units = new HashMap<>();
    private Map<String, Stream> streams = new HashMap<>();

    // Custom Feed Stream that feeds into the flowsheet
    private Stream feedStream;

    public Flowsheet() {
        // Initialize default feed stream
        double[] defaultPsd = new double[Stream.NUM_SIZE_CLASSES];
        for (int i = 0; i < Stream.NUM_SIZE_CLASSES; i++) {
            // Standard feed size distribution: more fines, less coarse
            defaultPsd[i] = 100.0 * Math.pow(Stream.SIZE_CLASSES[i] / 50.0, 0.5);
            if (defaultPsd[i] > 100.0) defaultPsd[i] = 100.0;
        }
        feedStream = new Stream("FEED", 100.0, 150.0, 2.7, defaultPsd);
    }

    public void addUnit(UnitModel unit) {
        units.put(unit.getId(), unit);
    }

    public void removeUnit(String unitId) {
        units.remove(unitId);
        // Clean up connected streams
        List<String> streamsToRemove = new ArrayList<>();
        for (Stream stream : streams.values()) {
            if (unitId.equals(stream.getSourceUnitId()) || unitId.equals(stream.getDestUnitId())) {
                streamsToRemove.add(stream.getId());
            }
        }
        for (String streamId : streamsToRemove) {
            removeStream(streamId);
        }
    }

    public Map<String, UnitModel> getUnits() {
        return units;
    }

    public Map<String, Stream> getStreams() {
        return streams;
    }

    public Stream getFeedStream() {
        return feedStream;
    }

    public void setFeedStream(Stream feedStream) {
        this.feedStream = feedStream;
    }

    public void addStream(Stream stream) {
        streams.put(stream.getId(), stream);

        // Update connections in units
        if (stream.getSourceUnitId() != null) {
            UnitModel source = units.get(stream.getSourceUnitId());
            if (source != null) {
                source.addOutputStream(stream.getId());
            }
        }
        if (stream.getDestUnitId() != null) {
            UnitModel dest = units.get(stream.getDestUnitId());
            if (dest != null) {
                dest.addInputStream(stream.getId());
            }
        }
    }

    public void removeStream(String streamId) {
        Stream stream = streams.get(streamId);
        if (stream != null) {
            if (stream.getSourceUnitId() != null) {
                UnitModel source = units.get(stream.getSourceUnitId());
                if (source != null) {
                    source.getOutputStreams().remove(streamId);
                }
            }
            if (stream.getDestUnitId() != null) {
                UnitModel dest = units.get(stream.getDestUnitId());
                if (dest != null) {
                    dest.getInputStreams().remove(streamId);
                }
            }
            streams.remove(streamId);
        }
    }

    public void clear() {
        units.clear();
        streams.clear();
    }
}
