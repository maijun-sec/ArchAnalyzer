package core;

import java.util.List;

/**
 * The type with the accessor: it reads its own state and nothing else.
 */
public class Holder {

    /** The state of the type. */
    private int value;

    /** Reads the state of the type: it is an accessor. */
    public int getValue() {
        return value;
    }
}

/**
 * The base of the hierarchy: the type that derives from it overrides its member.
 */
public class Base {

    /** Describes the type. */
    public String describe() {
        return "base";
    }
}

/**
 * The type that overrides the member of its base.
 */
public class Derived extends Base {

    /** Describes the type. */
    @Override
    public String describe() {
        return "derived";
    }
}

/**
 * The type that holds the data that the other package reads.
 */
public class Helper {

    /** The first attribute that the readers read. */
    public int one;

    /** The second attribute that the readers read. */
    public int two;

    /** The third attribute that the readers read. */
    public int three;
}

/**
 * The second type of the pair of parameters that travel together.
 */
public class Counter {

    /** The state of the counter. */
    public int count;
}

/**
 * The type that is abstract in the language that has abstract classes.
 */
public class Sketch {

    /** The state of the sketch. */
    public int mark;
}

/**
 * The type that is an alias in the language that has type aliases.
 */
public class Alias {

    /** The state of the alias. */
    public int value;
}
