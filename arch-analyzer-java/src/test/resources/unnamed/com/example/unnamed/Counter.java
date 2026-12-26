package com.example.unnamed;

public class Counter {

    private int total;

    public int add(int value) {
        total += value;
        return total;
    }

    /**
     * The unnamed variable of Java 22 leaves the name of the variable
     * free: the loop and the catch below name no variable at all.
     */
    public int sum(int[] values) {
        int sum = 0;
        for (int _ : values) {
            sum = add(sum);
        }
        return sum;
    }

    public int parse(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException _) {
            return 0;
        }
    }
}
