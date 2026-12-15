package app;

import core.Counter;
import core.Helper;

/**
 * The first of the three readers: they take the same pair of parameters.
 */
public class ReaderOne {

    /** Reads the state of the helper of the other package. */
    public int read(Helper helper, Counter counter) {
        return helper.one + helper.two + helper.three;
    }
}

/**
 * The second of the three readers.
 */
public class ReaderTwo {

    /** Reads the state of the helper of the other package. */
    public int read(Helper helper, Counter counter) {
        return helper.one + helper.two + helper.three;
    }
}

/**
 * The third of the three readers.
 */
public class ReaderThree {

    /** Reads the state of the helper of the other package. */
    public int read(Helper helper, Counter counter) {
        return helper.one + helper.two + helper.three;
    }
}

/**
 * The caller that fills the parameters of the readers.
 */
public class Caller {

    /** Calls the three readers with a helper and with a counter. */
    public int call() {
        Helper helper = new Helper();
        Counter counter = new Counter();
        ReaderOne one = new ReaderOne();
        ReaderTwo two = new ReaderTwo();
        ReaderThree three = new ReaderThree();
        return one.read(helper, counter)
                + two.read(helper, counter)
                + three.read(helper, counter);
    }
}
