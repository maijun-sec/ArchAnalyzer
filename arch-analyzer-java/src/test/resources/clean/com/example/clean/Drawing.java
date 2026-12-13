package com.example.clean;

import java.util.ArrayList;
import java.util.List;

/**
 * A drawing that holds shapes.
 *
 * <p>The drawing asks the shapes for their area; it does not read their
 * state, because the state of a shape is the business of the shape.
 */
public class Drawing {

    /** The shapes of the drawing. */
    private final List<Shape> shapes = new ArrayList<>();

    /**
     * Puts a shape into the drawing.
     *
     * @param shape the shape
     */
    public void add(Shape shape) {
        shapes.add(shape);
    }

    /**
     * The number of shapes of the drawing.
     *
     * @return the number of shapes
     */
    public int size() {
        return shapes.size();
    }

    /**
     * The total area of the shapes of the drawing.
     *
     * @return the total area
     */
    public double totalArea() {
        double total = 0.0;
        for (Shape shape : shapes) {
            total = total + shape.area();
        }
        return total;
    }
}
