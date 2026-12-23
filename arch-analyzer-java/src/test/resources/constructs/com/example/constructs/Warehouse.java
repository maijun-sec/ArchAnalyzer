package com.example.constructs;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** A warehouse whose stock is built once, when the class is loaded. */
public class Warehouse {

    private static final Map<String, Item> STOCK;

    private Item lead;

    static {
        STOCK = new HashMap<>();
        STOCK.put("first", new Item("first"));
    }

    {
        this.lead = new Item("lead");
    }

    public Warehouse() {
    }

    /** The name of the leading item. */
    public String leadName() {
        return lead.getName();
    }

    /** A reference to a method of another type. */
    public Function<Item, String> nameOf() {
        return Item::getName;
    }

    /** A reference to the constructor of a type. */
    public Function<String, Item> fresh() {
        return Item::new;
    }

    /** The item that the value stands for, when it is one. */
    public Object pick(Object value) {
        if (value instanceof Item item) {
            return item;
        }
        return null;
    }

    /** The stock of the warehouse, read through a resource. */
    public void read() {
        try (Stock stock = new Stock()) {
            stock.read();
        }
    }

    /** The name of the item that the value stands for, when there is one. */
    public String byKind(Object value) {
        return switch (value) {
            case Item item when item != null -> "lead";
            default -> "none";
        };
    }
}