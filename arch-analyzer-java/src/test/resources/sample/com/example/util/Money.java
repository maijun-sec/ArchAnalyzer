package com.example.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** A small, cohesive utility that should not trigger any design flaw. */
public final class Money {

    private final BigDecimal amount;

    private Money(BigDecimal amount) {
        this.amount = amount;
    }

    public static Money of(double value) {
        return new Money(BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP));
    }

    public Money plus(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money minus(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    public BigDecimal amount() {
        return amount;
    }

    @Override
    public String toString() {
        return amount.toString();
    }
}
