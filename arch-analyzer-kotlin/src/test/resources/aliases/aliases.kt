package aliases

/**
 * The order of the sample.
 */
class Order(val id: Int, val total: Int)

/**
 * Another name of the order.
 *
 * An alias is not a class of its own: the language gives a second name to a
 * type that already exists. The name the code wrote has to be in the model,
 * and the dependency of the code on the type the alias names has to be there
 * as well.
 */
typealias OrderAlias = Order

/**
 * The client of the alias.
 */
class Client {

    private val order: OrderAlias = Order(1, 2)

    fun total(): Int = order.total
}
