package rules.method.chains;

/**
 * The type the chain of calls walks over.
 */
class Leaf {

    public Leaf next() {
        return this;
    }

    public int value() {
        return 1;
    }
}

/**
 * A method that walks a chain of six calls.
 *
 * chain_length = 6, and the criterion of the rule is chain_length >= 5.
 */
public class Chained {

    private final Leaf leaf = new Leaf();

    public int length() {
        return leaf.next().next().next().next().next().value();
    }
}
