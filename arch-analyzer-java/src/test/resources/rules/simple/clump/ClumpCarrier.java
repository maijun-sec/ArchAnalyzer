package rules.simple.clump;

/**
 * A type that travels with another one.
 */
class Name {
}

/**
 * Another type that travels with the first one.
 */
class Ratio {
}

/**
 * A third type that travels with the first one.
 */
class Size {
}

/**
 * A type that carries the two groups, once each.
 */
class ClumpSourceOne {

    public void take(Name name, Ratio ratio) {
    }

    public void give(Name name, Size size) {
    }
}

/**
 * A type that carries the two groups, once each.
 */
class ClumpSourceTwo {

    public void take(Name name, Ratio ratio) {
    }

    public void give(Name name, Size size) {
    }
}

/**
 * A type that carries the two groups, once each.
 */
class ClumpSourceThree {

    public void take(Name name, Ratio ratio) {
    }

    public void give(Name name, Size size) {
    }
}

/**
 * The type that carries both groups in one signature.
 *
 * The pair Name and Ratio travels together in three signatures and so does
 * the pair Name and Size, so there are two groups, and this type carries
 * both of them whole: clump_params = 2. The criterion of the rule is
 * clump_params >= 2.
 */
public class ClumpCarrier {

    public void carry(Name name, Ratio ratio, Size size) {
    }
}
