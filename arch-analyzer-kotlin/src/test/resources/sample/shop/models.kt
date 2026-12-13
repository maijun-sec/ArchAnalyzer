package shop.models

/**
 * The customer of the shop.
 *
 * The class carries the data of a customer and hands it out again and again
 * without adding any behaviour of its own: it is a data class.
 */
data class Customer(val id: String, val name: String, val email: String, val phone: String)

/**
 * An order that a customer placed.
 */
data class Order(val id: String, val customer: Customer, val total: Double, val date: String)

/**
 * A product of the shop.
 */
data class Product(val sku: String, val name: String, val stock: Int, val price: Double)

/**
 * One line of an order.
 */
data class Line(val sku: String, val quantity: Int, val price: Double)

/**
 * The cart of a customer: the lines that are not paid for yet.
 */
class Cart(val owner: Customer, val lines: List<Line>) {

    /**
     * The sum of the lines of the cart.
     */
    fun total(): Double {
        var sum = 0.0
        for (line in lines) {
            sum = sum + line.price * line.quantity
        }
        return sum
    }
}

/**
 * The address a customer lives at.
 */
class Address(val street: String, val city: String)

/**
 * The payment of an order.
 */
class Payment(val method: String, val amount: Double)

/**
 * The shipment of an order.
 */
class Shipment(val carrier: String, val tracking: String)

/**
 * The discount of an order.
 */
class Discount(val code: String, val percent: Double)

/**
 * The coupon of a customer.
 */
class Coupon(val code: String, val percent: Double)
