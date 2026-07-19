package com.modsim.android.models;

import com.modsim.android.core.Stream;
import java.util.ArrayList;
import java.util.List;

public abstract class UnitModel {
    protected String id;
    protected String type;
    protected double[] parameters;
    protected List<String> inputStreams = new ArrayList<>();
    protected List<String> outputStreams = new ArrayList<>();
    protected float x = 100.0f;
    protected float y = 100.0f;

    public UnitModel(String id, String type, int numParams) {
        this.id = id;
        this.type = type;
        this.parameters = new double[numParams];
    }

    public String getId() {
        return id;
    }

    public String getType() {
        return type;
    }

    public double[] getParameters() {
        return parameters;
    }

    public void setParameters(double[] parameters) {
        if (parameters != null && parameters.length == this.parameters.length) {
            System.arraycopy(parameters, 0, this.parameters, 0, parameters.length);
        }
    }

    public List<String> getInputStreams() {
        return inputStreams;
    }

    public List<String> getOutputStreams() {
        return outputStreams;
    }

    public float getX() {
        return x;
    }

    public void setX(float x) {
        this.x = x;
    }

    public float getY() {
        return y;
    }

    public void setY(float y) {
        this.y = y;
    }

    public void addInputStream(String streamId) {
        if (!inputStreams.contains(streamId)) {
            inputStreams.add(streamId);
        }
    }

    public void addOutputStream(String streamId) {
        if (!outputStreams.contains(streamId)) {
            outputStreams.add(streamId);
        }
    }

    public abstract void simulate(List<Stream> inputs, List<Stream> outputs);
}
