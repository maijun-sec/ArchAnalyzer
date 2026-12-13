package sealed

/**
 * The shape of the sample.
 *
 * A sealed class cannot be created: only the classes that extend it in the
 * same file can, and the language names them.
 */
sealed class Shape {

    /**
     * A round shape.
     */
    class Circle(val radius: Int) : Shape()

    /**
     * A square shape.
     */
    class Square(val side: Int) : Shape()
}
