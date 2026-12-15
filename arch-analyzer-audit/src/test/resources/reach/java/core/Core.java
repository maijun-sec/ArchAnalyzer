package core;

import config.Settings;

/**
 * The base of the hierarchy: it holds the state that the middle reads.
 */
public class Base {

    /** The state of the base. */
    protected int total;

    /** Reads the state of the base. */
    public int value(int amount) {
        return total + amount;
    }
}

/**
 * The middle: it reads the state of its ancestor.
 */
public class Middle extends Base {

    /** Reads the state of the ancestor. */
    public int use(int amount) {
        return super.total + amount;
    }
}

/**
 * The first of the two twins: they write the same lines.
 */
public class TwinOne extends Base {

    /** The body that the other twin writes as well. */
    public int same(int amount) {
        int left = amount + 1;
        int right = amount + 2;
        int sum = left + right;
        int total = sum + amount;
        return total;
    }
}

/**
 * The second of the two twins.
 */
public class TwinTwo extends Base {

    /** The body that the other twin writes as well. */
    public int same(int amount) {
        int left = amount + 1;
        int right = amount + 2;
        int sum = left + right;
        int total = sum + amount;
        return total;
    }
}

/**
 * The registry: three types read its state.
 */
public class Registry {

    /** The state that three types read. */
    public int count;

    /** Hands the registry over. */
    public Registry next() {
        return this;
    }

    /** Reads the state of the registry. */
    public int read() {
        return count;
    }
}

/**
 * The first reader of the shared state.
 */
public class ReaderOne {

    /** Reads the state of the registry. */
    public int read(Registry registry, Settings settings) {
        return registry.count;
    }
}

/**
 * The second reader of the shared state.
 */
public class ReaderTwo {

    /** Reads the state of the registry. */
    public int read(Registry registry, Settings settings) {
        return registry.count;
    }
}

/**
 * The third reader of the shared state.
 */
public class ReaderThree {

    /** Reads the state of the registry. */
    public int read(Registry registry, Settings settings) {
        return registry.count;
    }
}

/**
 * The chain: a call made on the result of another call.
 */
public class Chain {

    /** The chain of calls. */
    public int run(Registry registry) {
        return registry.next().read();
    }
}

/**
 * The type with the static member.
 */
public class Tally {

    /** The counter of the type. */
    private static int calls;

    /** Counts one more. */
    public static int count(int amount) {
        calls = calls + amount;
        return calls;
    }
}

/**
 * The reader of the data of the other package.
 */
public class Reader {

    /** Reads the rate of the settings of the other package. */
    public int read(Settings settings) {
        return settings.rate;
    }
}
