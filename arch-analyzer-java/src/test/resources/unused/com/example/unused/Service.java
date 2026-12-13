package com.example.unused;

import java.util.List;
import java.util.Map;

/**
 * A service that imports a type it never uses.
 *
 * <p>The unused import is the point of the sample: the rule has to find it,
 * and it has to leave the import that is used alone.
 */
public class Service {

    /** The names the service knows. */
    private final List<String> names = List.of();

    /**
     * The number of names the service knows.
     *
     * @return the number of names
     */
    public int size() {
        return names.size();
    }
}
