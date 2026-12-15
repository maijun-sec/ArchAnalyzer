package rules.simple.speculative;

/**
 * Eight members that nobody calls.
 *
 * nom = 8 and unused_members = 8. The criterion of the rule is
 * nom >= 8 and unused_members >= 5.
 */
public class Speculative {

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
