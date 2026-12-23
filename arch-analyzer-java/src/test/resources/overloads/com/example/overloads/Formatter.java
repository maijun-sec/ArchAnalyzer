package com.example.overloads;

/** A formatter with two methods that take the same types in another order. */
public class Formatter {

    public String format(String label, Object value) {
        return label + value;
    }

    public String format(Object value, String label) {
        return value + label;
    }
}
