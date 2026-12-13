package com.example.clean;

/**
 * A rectangle that knows its own size.
 *
 * <p>The class has a state of two attributes and the behaviour that belongs
 * to that state, and it does not reach into anybody else's data.
 */
public class Rectangle implements Shape {

    /** The width of the rectangle. */
    private final double width;

    /** The height of the rectangle. */
    private final double height;

    /**
     * A rectangle of a given size.
     *
     * @param width  the width
     * @param height the height
     */
    public Rectangle(double width, double height) {
        this.width = width;
        this.height = height;
    }

    @Override
    public double area() {
        return width * height;
    }

    /**
     * The distance around the rectangle.
     *
     * @return the perimeter
     */
    public double perimeter() {
        return 2 * (width + height);
    }
}
