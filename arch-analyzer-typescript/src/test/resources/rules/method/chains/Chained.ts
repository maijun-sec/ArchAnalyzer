/**
 * The type the chain of calls walks over.
 */
export class Leaf {

    public next(): Leaf {
        return this;
    }

    public value(): number {
        return 1;
    }
}

/**
 * A method that walks a chain of six calls.
 *
 * The reading of the field counts as a link of the chain as well, so
 * chain_length = 7, and the criterion of the rule is chain_length >= 5.
 */
export class Chained {

    private leaf: Leaf = new Leaf();

    public length(): number {
        return this.leaf.next().next().next().next().next().value();
    }
}
