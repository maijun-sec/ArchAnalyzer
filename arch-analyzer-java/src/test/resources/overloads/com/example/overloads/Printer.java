package com.example.overloads;

/** A printer with four methods that share their name and their arity. */
public class Printer {

    public String print(int value) {
        return Integer.toString(value);
    }

    public String print(long value) {
        return Long.toString(value);
    }

    public String print(String value) {
        return value;
    }

    public String print(Object value) {
        return String.valueOf(value);
    }
}
