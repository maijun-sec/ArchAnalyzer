package rules.simple.diverge;

/**
 * The type that five different clients call.
 *
 * nom = 8 and client_classes = 5. The criterion of the rule is
 * nom >= 8 and client_classes >= 5.
 */
public class DivergeTarget {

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

    public int five() {
        return 5;
    }

    public int six() {
        return 6;
    }

    public int seven() {
        return 7;
    }

    public int eight() {
        return 8;
    }
}

/**
 * A client that calls the one member of the target.
 */
class ClientOne {

    public int use(DivergeTarget target) {
        return target.one();
    }
}

/**
 * A client that calls the two member of the target.
 */
class ClientTwo {

    public int use(DivergeTarget target) {
        return target.two();
    }
}

/**
 * A client that calls the three member of the target.
 */
class ClientThree {

    public int use(DivergeTarget target) {
        return target.three();
    }
}

/**
 * A client that calls the four member of the target.
 */
class ClientFour {

    public int use(DivergeTarget target) {
        return target.four();
    }
}

/**
 * A client that calls the five member of the target.
 */
class ClientFive {

    public int use(DivergeTarget target) {
        return target.five();
    }
}
