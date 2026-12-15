package audit.core;

/**
 * The base of the hierarchy: it is abstract and it holds the state.
 */
public abstract class Base {

    /** The state of the base. */
    protected int seed;

    /** Reads the state of the base: it is an accessor. */
    public int value() {
        return seed;
    }
}

/**
 * The middle of the hierarchy.
 */
class Middle extends Base {

    /** Doubles the value of the base. */
    public int twice() {
        return value() * 2;
    }
}

/**
 * The leaf of the hierarchy.
 */
class Leaf extends Middle {

    /** Quadruples the value of the base. */
    public int quad() {
        return twice() * 2;
    }
}

/**
 * A contract.
 */
interface Contract {

    /** The operation of the contract. */
    int contract();
}

/**
 * The type that keeps the contract.
 */
class ContractImpl implements Contract {

    /** Keeps the contract. */
    public int contract() {
        return 7;
    }
}

/**
 * An enumeration.
 */
enum Color {

    /** The first colour. */
    RED,
    /** The second colour. */
    GREEN,
    /** The third colour. */
    BLUE
}

/**
 * The counter of the module.
 */
class Counter {

    /** The state of the counter: Java has no module level variable, so the state of the module is a static attribute of the type that owns it. */
    public static int total;

    /** Counts one more. */
    public int bump() {
        total = total + 1;
        return total;
    }
}

/**
 * The recursion.
 */
class Recur {

    /** The factorial: the member calls itself. */
    public int fact(int n) {
        if (n <= 1) {
            return 1;
        }
        return n * fact(n - 1);
    }
}

/**
 * The type with two members of the same body.
 */
class Twin {

    /** The first one. */
    public int one() {
        int a = 1;
        int b = 2;
        int c = 3;
        int d = 4;
        int e = 5;
        return a + b + c + d + e;
    }

    /** The second one: the same body as the first one. */
    public int two() {
        int a = 1;
        int b = 2;
        int c = 3;
        int d = 4;
        int e = 5;
        return a + b + c + d + e;
    }
}