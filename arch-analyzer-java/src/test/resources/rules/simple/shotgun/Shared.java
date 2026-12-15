package rules.simple.shotgun;

/**
 * Two attributes that three other types read.
 *
 * shared_attributes = 2 and noa = 3. The criterion of the rule is
 * shared_attributes >= 2 and noa >= 3.
 */
public class Shared {

    /** Read by the three readers below. */
    public int alpha;

    /** Read by the three readers below. */
    public int beta;

    /** Nobody else reads this one. */
    public int gamma;
}

/**
 * A reader of the two attributes.
 */
class ReaderOne {

    public int read(Shared shared) {
        return shared.alpha + shared.beta;
    }
}

/**
 * A reader of the two attributes.
 */
class ReaderTwo {

    public int read(Shared shared) {
        return shared.alpha + shared.beta;
    }
}

/**
 * A reader of the two attributes.
 */
class ReaderThree {

    public int read(Shared shared) {
        return shared.alpha + shared.beta;
    }
}
