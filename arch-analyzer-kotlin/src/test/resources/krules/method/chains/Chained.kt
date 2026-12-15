package chains

/**
 * The type the chain of calls walks over.
 */
class Leaf {

    fun next(): Leaf {
        return this
    }

    fun value(): Int {
        return 1
    }
}

/**
 * A method that walks a chain of six calls.
 *
 * The reading of the property is not a link of the chain: the chain is
 * built of the calls alone, so chain_length = 6, and the criterion of the
 * rule is chain_length >= 5.
 */
class Chained {

    private val leaf: Leaf = Leaf()

    fun length(): Int {
        return this.leaf.next().next().next().next().next().value()
    }
}
