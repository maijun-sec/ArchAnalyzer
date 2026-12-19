package rules.method.intensive;

/**
 * The first of the three types whose operations the method of the other file
 * calls.
 */
public class First {

    public int one() {
        return 1;
    }

    public int two() {
        return 2;
    }

    public int three() {
        return 3;
    }

    public int four() {
        return 4;
    }
}

/**
 * The second of the three.
 */
public class Second {

    public int one() {
        return 1;
    }

    public int two() {
        return 2;
    }

    public int three() {
        return 3;
    }

    public int four() {
        return 4;
    }
}

/**
 * The third of the three.
 */
public class Third {

    public int one() {
        return 1;
    }

    public int two() {
        return 2;
    }

    public int three() {
        return 3;
    }

    public int four() {
        return 4;
    }
}

/**
 * A type with three operations only: the method that calls them makes too
 * few calls to be an intensive coupling.
 */
public class Sparse {

    public int one() {
        return 1;
    }

    public int two() {
        return 2;
    }

    public int three() {
        return 3;
    }
}
