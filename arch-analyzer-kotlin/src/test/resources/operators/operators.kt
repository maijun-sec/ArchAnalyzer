package operators

/**
 * The money of the sample: it overloads the operator that adds two amounts.
 */
class Money(val amount: Int) {

    /**
     * Adds two amounts.
     */
    operator fun plus(other: Money): Money = Money(amount + other.amount)

    /**
     * Adds two amounts the infix way.
     */
    infix fun plusExtra(other: Money): Money = Money(amount + other.amount)
}

/**
 * The purse of the sample: it adds the coins it holds.
 */
class Wallet(val coins: List<Money>) {

    /**
     * The sum of the coins, added with the operator.
     */
    fun total(): Money {
        var sum = Money(0)
        for (coin in coins) {
            sum = sum + coin
        }
        return sum
    }

    /**
     * The sum of the coins, added the infix way.
     */
    fun totalExtra(): Money {
        var sum = Money(0)
        for (coin in coins) {
            sum = sum plusExtra coin
        }
        return sum
    }
}
