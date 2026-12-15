package com.example.truth

/**
 * The sample of the ground truth of the measures.
 *
 * Every number of this file can be counted by hand, and the test of the
 * measures compares the numbers of the tool with them. The file is small on
 * purpose: a value that cannot be checked with a pencil is a value that
 * cannot be trusted.
 */
class Shop {

    /** A public attribute: it is visible to everyone. */
    val open: Int = 0

    /** A private attribute: it is visible to the class alone. */
    private var closed: Int = 0

    /**
     * Reads the state of the shop and adds the price of the goods.
     *
     * The complexity is three: the method has two decisions, so the
     * complexity is one plus two. The nesting is two, because the second
     * decision sits inside the first one.
     */
    fun price(goods: Goods, limit: Int): Int {
        var result = open
        if (goods.count > limit) {
            if (goods.weight > 0) {
                result = result + goods.price
            } else {
                result = result - 1
            }
        } else {
            result = 0
        }
        return result
    }

    /**
     * Counts one more.
     *
     * The complexity is one and the nesting is zero: there is no decision
     * in the body.
     */
    fun count() {
        closed = closed + 1
    }

    /**
     * Reads the public attribute of the shop.
     *
     * The method does nothing but read the state of its own class, but
     * Kotlin does not make a function an accessor by its name: only a
     * property is one.
     */
    fun readOpen(): Int {
        return open
    }
}

/**
 * The goods of the shop, the type the shop reads the state of.
 *
 * The attributes are public, so the shop reaches them directly and the
 * measure of the foreign data counts them.
 */
class Goods {

    /** The number of the goods. */
    val count: Int = 0

    /** The weight of the goods. */
    val weight: Int = 0

    /** The price of the goods. */
    val price: Int = 0

    /**
     * The total price of the goods, with the shipping added.
     */
    fun total(shipping: Int): Int {
        return price + shipping
    }
}
