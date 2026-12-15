/**
 * The type the chain of calls walks over.
 */
class Leaf {

    next() {
        return this;
    }

    value() {
        return 1;
    }
}

/**
 * A method that walks a chain of six calls.
 *
 * chain_length = 7, because the reading of the field is a link of the chain
 * as well, and the criterion of the rule is chain_length >= 5.
 */
class Chained {

    /** @type {Leaf} */
    leaf = new Leaf();

    length() {
        return this.leaf.next().next().next().next().next().value();
    }
}
