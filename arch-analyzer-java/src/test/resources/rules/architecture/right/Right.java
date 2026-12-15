package rules.architecture.right;

import rules.architecture.left.Left;

/**
 * The other half of the cycle.
 *
 * <p>The two packages call each other, which is what a cycle of the
 * package graph is made of.
 */
public class Right {

    private int counter;

    public int use(Left left) {
        counter = counter + 1;
        return left.value(counter);
    }

    public int value(int argument) {
        int result = argument;
        result = result + counter;
        return result;
    }
}
