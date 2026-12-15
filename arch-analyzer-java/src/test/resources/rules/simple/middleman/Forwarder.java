package rules.simple.middleman;

/**
 * The type that does the work.
 */
class Target {

    public int first(int value) {
        return value + 1;
    }

    public int second(int value) {
        return value + 2;
    }
}

/**
 * Every member of it hands its work on to the target.
 *
 * The target comes in as a parameter, so that no member of this type
 * touches data of its own: delegations = 2 and nom = 2. The criterion of
 * the rule is nom >= 2 and delegations >= nom - 1.
 */
public class Forwarder {

    public int first(Target target, int value) {
        return target.first(value);
    }

    public int second(Target target, int value) {
        return target.second(value);
    }
}
