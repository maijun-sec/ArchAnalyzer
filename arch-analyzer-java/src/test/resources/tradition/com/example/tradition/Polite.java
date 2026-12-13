package com.example.tradition;

/**
 * A type that only implements the contract and adds nothing of its own.
 *
 * <p>It replaces the operation of the interface, but an interface carries a
 * contract and not an implementation, so it inherits no behaviour at all.
 */
public class Polite implements Greeter {

    @Override
    public String greet() {
        return "good day";
    }
}
