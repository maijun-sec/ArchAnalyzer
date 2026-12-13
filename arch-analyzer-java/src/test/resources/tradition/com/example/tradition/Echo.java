package com.example.tradition;

/**
 * A type that inherits the operation of its base and adds nothing of its own.
 */
public class Echo extends Base {

    @Override
    public String greet() {
        return "hello";
    }
}
