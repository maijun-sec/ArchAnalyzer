package com.example.constructs;

/** An amount of money, with a compact constructor that checks it. */
public record Money(int cents, String currency) {

    public Money {
        if (cents < 0) {
            throw new IllegalArgumentException("cents");
        }
    }
}