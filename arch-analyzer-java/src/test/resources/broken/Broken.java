package broken;

/**
 * A file the parser cannot read.
 *
 * The statement below has no semicolon, so the parser reports a problem
 * and the class holds no type at all.
 */
public class Broken {

    public int value() {
        return 1
    }
}
