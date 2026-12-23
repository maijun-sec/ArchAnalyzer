package com.example.overloads;

/**
 * A holder whose overloads take arrays of different element types.
 *
 * <p>The generic one is the one a solver is tempted to pick, because it
 * fits every array of every type.
 */
public class Holder {

    public <T> String hold(T[] values) {
        return "generic";
    }

    public String hold(int[] values) {
        return "ints";
    }

    public String hold(long[] values) {
        return "longs";
    }

    public String hold(double[] values) {
        return "doubles";
    }
}
