package com.example.unnamed;

import java.util.ArrayList;
import java.util.List;

public class Registry {

    private final List<Counter> counters = new ArrayList<>();

    public void add(int value) {
        counters.add(new Counter().add(value));
    }
}
