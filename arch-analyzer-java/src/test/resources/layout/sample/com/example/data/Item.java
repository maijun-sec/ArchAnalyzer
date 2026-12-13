package com.example.data;

/**
 * An item of the project.
 */
public class Item {

    private final String name;

    /**
     * Builds an item.
     *
     * @param name the name of the item
     */
    public Item(String name) {
        this.name = name;
    }

    /**
     * The name of the item.
     *
     * @return the name
     */
    public String name() {
        return this.name;
    }
}
