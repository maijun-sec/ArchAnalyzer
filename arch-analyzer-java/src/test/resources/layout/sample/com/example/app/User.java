package com.example.app;

import com.example.data.Item;

/**
 * A user that holds an item.
 *
 * <p>The package of this file does not follow the directory it lives in: the
 * file is under {@code layout/sample/com/example/app} while it declares the
 * package {@code com.example.app}. That is the shape of a build with more
 * than one module.
 */
public class User {

    private final Item item;

    /**
     * Builds a user.
     *
     * @param item the item the user holds
     */
    public User(Item item) {
        this.item = item;
    }

    /**
     * The name of the item the user holds.
     *
     * @return the name
     */
    public String itemName() {
        return this.item.name();
    }
}
