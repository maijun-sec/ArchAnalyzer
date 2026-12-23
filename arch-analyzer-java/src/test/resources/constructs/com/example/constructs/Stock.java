package com.example.constructs;

/** A stock that has to be closed when it is not needed any more. */
public class Stock implements AutoCloseable {

    private int count;

    public void read() {
        count = count + 1;
    }

    @Override
    public void close() {
        count = 0;
    }
}