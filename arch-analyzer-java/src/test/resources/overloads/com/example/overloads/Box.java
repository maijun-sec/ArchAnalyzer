package com.example.overloads;

/** A box with two constructors that share their name and their arity. */
public class Box {

    private final int size;
    private final String label;

    public Box(int size) {
        this.size = size;
        this.label = "";
    }

    public Box(String label) {
        this.size = 0;
        this.label = label;
    }

    public String describe() {
        return size + ":" + label;
    }
}
