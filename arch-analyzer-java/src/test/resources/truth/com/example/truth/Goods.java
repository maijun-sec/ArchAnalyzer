package com.example.truth;

/**
 * The goods of the shop, the type the shop reads the state of.
 *
 * <p>The attributes are public, so the shop reaches them directly and the
 * measure of the foreign data counts them. A type that hands out its three
 * attributes and that has one method is an exposed state as well, so the
 * rule of the exposed state reports it.
 */
public class Goods {

    /** The number of the goods. */
    public int count;

    /** The weight of the goods. */
    public int weight;

    /** The price of the goods. */
    public int price;

    /**
     * The total price of the goods, with the shipping added.
     *
     * <p>The method reads the price of its own class, so it is an accessor
     * and it is counted as one.
     *
     * @param shipping the price of the shipping
     * @return the total price
     */
    public int total(int shipping) {
        return price + shipping;
    }
}
