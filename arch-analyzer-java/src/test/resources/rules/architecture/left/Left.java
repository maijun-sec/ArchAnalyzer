package rules.architecture.left;

import rules.architecture.right.Right;

/**
 * One half of a cycle.
 *
 * <p>This package depends on the other one and the other one depends on
 * this one, so the package graph holds a cycle of two packages.
 */
public class Left {

    private int counter;

    public int use(Right right) {
        counter = counter + 1;
        return right.value(counter);
    }

    public int value(int argument) {
        return argument + counter;
    }
}
