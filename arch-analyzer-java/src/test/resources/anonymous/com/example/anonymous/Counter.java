package com.example.anonymous;

import java.util.Iterator;

/**
 * A counter that hands out its values through an anonymous iterator.
 *
 * The anonymous class declares a field of its own, and the field is read
 * inside the anonymous class. The name is written in the source, so it is
 * not a gap of the model.
 */
public class Counter {

    /** The number of the values that were handed out. */
    private int handed;

    /**
     * @return an iterator over the values of this counter
     */
    public Iterator<Integer> values() {
        return new Iterator<Integer>() {

            /** The value that comes next. */
            private int next = 1;

            @Override
            public boolean hasNext() {
                return next <= handed;
            }

            @Override
            public Integer next() {
                handed = handed + 1;
                return next++;
            }
        };
    }

    /**
     * @return the number of the values that were handed out
     */
    public int handed() {
        return handed;
    }
}
