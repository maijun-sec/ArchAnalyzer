package shop.services

import shop.models.Address
import shop.models.Cart
import shop.models.Coupon
import shop.models.Customer
import shop.models.Discount
import shop.models.Order
import shop.models.Payment
import shop.models.Product
import shop.models.Shipment

/**
 * The receipt of an order.
 *
 * The class hands the receipt out step by step: every step returns the
 * receipt itself, so that the steps can be chained.
 */
class Receipt(private val order: Order) {

    private var text: String = ""

    /**
     * Writes the customer on the receipt.
     */
    fun withCustomer(customer: Customer): Receipt {
        text = text + customer.name
        return this
    }

    /**
     * Writes the sum of the order on the receipt.
     */
    fun withTotal(): Receipt {
        text = text + order.total
        return this
    }

    /**
     * Writes a note on the receipt.
     */
    fun withNote(note: String): Receipt {
        text = text + note
        return this
    }

    /**
     * Stamps the receipt.
     */
    fun withStamp(): Receipt {
        text = text + "!"
        return this
    }

    /**
     * The text of the receipt.
     */
    fun rendered(): String {
        return text
    }
}

/**
 * The service that carries the whole life of an order.
 *
 * It is the god class of the sample: it reaches into the state of many other
 * classes, it has many reasons to change and its members do not share any
 * state of their own.
 */
class OrderService {

    private val orders: MutableList<Order> = mutableListOf()
    private val customers: MutableList<Customer> = mutableListOf()
    private val problems: MutableList<String> = mutableListOf()
    private val prices: MutableList<Double> = mutableListOf()
    private var reserved: Int = 0
    private var delivered: Int = 0
    private var cancelled: Int = 0
    private var refunded: Int = 0
    private var settled: Int = 0

    /**
     * Registers an order and returns what it is worth.
     */
    fun register(order: Order, customer: Customer): Double {
        var total = order.total
        if (customer.email.isEmpty()) {
            total = 0.0
        }
        if (order.total > 1000) {
            total = total * 0.9
        } else if (order.total > 500) {
            total = total * 0.95
        }
        if (customer.id.isEmpty()) {
            total = 0.0
        }
        orders.add(order)
        customers.add(customer)
        return total
    }

    /**
     * Whether the order may be carried out.
     */
    fun check(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            good = false
        }
        if (order.total > 1000) {
            good = false
        }
        if (product.stock < 1) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        if (order.date.isEmpty()) {
            good = false
        }
        if (customer.name.isEmpty()) {
            good = false
        }
        return good
    }

    /**
     * The price of an order.
     */
    fun price(order: Order, product: Product): Double {
        var amount = product.price
        if (order.total > 1000) {
            amount = amount * 0.9
        } else if (order.total > 500) {
            amount = amount * 0.95
        }
        if (product.stock < 1) {
            amount = 0.0
        }
        prices.add(amount)
        return amount
    }

    /**
     * Whether the order may be reserved.
     */
    fun reserve(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            good = false
        }
        if (order.total > 1000) {
            good = false
        }
        if (product.stock < 1) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        if (order.date.isEmpty()) {
            good = false
        }
        reserved = reserved + 1
        return good
    }

    /**
     * Carries the order out.
     */
    fun deliver(order: Order, customer: Customer, product: Product): Double {
        var deliveredAmount = 0.0
        if (order.total > 0) {
            deliveredAmount = order.total
        }
        if (customer.email.isEmpty()) {
            deliveredAmount = 0.0
        }
        if (product.stock < 1) {
            deliveredAmount = 0.0
        }
        delivered = delivered + 1
        return deliveredAmount
    }

    /**
     * Cancels the order.
     */
    fun cancel(order: Order, customer: Customer, product: Product): Double {
        var cancelledAmount = 0.0
        if (order.total > 0) {
            cancelledAmount = order.total
        }
        if (customer.email.isEmpty()) {
            cancelledAmount = 0.0
        }
        if (product.stock < 1) {
            cancelledAmount = 0.0
        }
        cancelled = cancelled + 1
        return cancelledAmount
    }

    /**
     * Refunds the order.
     */
    fun refund(order: Order, customer: Customer, product: Product): Double {
        var refundedAmount = 0.0
        if (order.total > 500) {
            refundedAmount = order.total
        }
        if (customer.email.isEmpty()) {
            refundedAmount = 0.0
        }
        if (product.stock < 1) {
            refundedAmount = 0.0
        }
        refunded = refunded + 1
        return refundedAmount
    }

    /**
     * Settles the order.
     */
    fun settle(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            good = false
        }
        if (order.total > 1000) {
            good = false
        }
        if (product.stock < 1) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        if (order.date.isEmpty()) {
            good = false
        }
        settled = settled + 1
        return good
    }

    /**
     * Archives the order.
     */
    fun archive(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            good = false
        }
        if (order.total > 1000) {
            good = false
        }
        if (product.stock < 1) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        if (order.date.isEmpty()) {
            good = false
        }
        problems.add("archived")
        return good
    }

    /**
     * Looks at everything that belongs to an order at once.
     *
     * The method cares more about the data of the other classes than about
     * its own: it is the feature envy of the sample.
     */
    fun inspect(order: Order, customer: Customer, product: Product): String {
        var seen = ""
        seen = seen + order.id
        seen = seen + order.total
        seen = seen + order.date
        seen = seen + order.customer.id
        seen = seen + customer.id
        seen = seen + customer.name
        seen = seen + customer.email
        seen = seen + customer.phone
        seen = seen + product.sku
        seen = seen + product.name
        seen = seen + product.stock
        seen = seen + product.price
        return seen
    }

    /**
     * The receipt of an order.
     *
     * The receipt is put together step by step, and every step is a call on
     * the result of the one before: it is the message chain of the sample.
     */
    fun receipt(order: Order, customer: Customer, note: String): String {
        return Receipt(order).withCustomer(customer).withTotal().withNote(note).withStamp().rendered()
    }

    /**
     * Whether the order is confirmed.
     */
    fun confirm(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            good = false
        }
        if (order.total > 1000) {
            good = false
        }
        if (product.stock < 1) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        if (order.date.isEmpty()) {
            good = false
        }
        if (customer.id.isEmpty()) {
            good = false
        }
        return good
    }

    /**
     * Whether the order is complete.
     */
    fun complete(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            good = false
        }
        if (order.total > 1000) {
            good = false
        }
        if (product.stock < 1) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        if (order.date.isEmpty()) {
            good = false
        }
        if (customer.phone.isEmpty()) {
            good = false
        }
        return good
    }

    /**
     * Settles an order.
     *
     * The signature of the method carries everything the settlement needs,
     * one parameter after the other: it is the long parameter list of the
     * sample.
     */
    fun settleAll(order: Order, customer: Customer, product: Product, cart: Cart,
                  address: Address, payment: Payment, shipment: Shipment,
                  discount: Discount, coupon: Coupon): Double {
        var total = order.total
        total = total + payment.amount
        total = total - discount.percent
        total = total - coupon.percent
        total = total + cart.total()
        total = total + product.price
        total = total + address.city.length
        total = total + shipment.carrier.length
        total = total + customer.name.length
        return total
    }

    /**
     * Looks into the order and into everything around it.
     *
     * The method nests its decisions four levels deep: it is the deep nesting
     * of the sample.
     */
    fun deep(order: Order, customer: Customer, product: Product): Boolean {
        var good = true
        if (customer.email.isEmpty()) {
            if (order.total > 1000) {
                if (product.stock < 1) {
                    if (order.date.isEmpty()) {
                        good = false
                    }
                }
            }
        }
        return good
    }

    /**
     * The class of an order.
     *
     * The method has one branch for every class of order there is: it is the
     * complex function of the sample.
     */
    fun classify(order: Order): String {
        return when {
            order.total < 0 -> "negative"
            order.total < 1 -> "empty"
            order.total < 2 -> "one"
            order.total < 3 -> "two"
            order.total < 4 -> "three"
            order.total < 5 -> "four"
            order.total < 6 -> "five"
            order.total < 7 -> "six"
            order.total < 8 -> "seven"
            order.total < 9 -> "eight"
            order.total < 10 -> "nine"
            order.total < 11 -> "ten"
            order.total < 12 -> "eleven"
            order.total < 13 -> "twelve"
            order.total < 14 -> "thirteen"
            order.total < 15 -> "fourteen"
            order.total < 16 -> "fifteen"
            order.total < 17 -> "sixteen"
            order.total < 18 -> "seventeen"
            order.total < 19 -> "eighteen"
            order.total < 20 -> "nineteen"
            order.total < 21 -> "twenty"
            else -> "many"
        }
    }

    /**
     * The whole report of an order.
     *
     * The function is long on purpose: it says 15 things about
     * the order, the customer, the product and the cart, one after the other,
     * and every one of them is a reason to change it.
     */
    fun fullReport(order: Order, customer: Customer, product: Product, cart: Cart): String {
        var report = "report"
        report = report + " " + customer.name
        report = report + " " + customer.email
        report = report + " " + customer.phone
        report = report + " " + customer.id
        report = report + " " + order.id
        report = report + " " + order.total
        report = report + " " + order.date
        report = report + " " + order.customer.id
        report = report + " " + product.sku
        report = report + " " + product.name
        report = report + " " + product.stock
        report = report + " " + product.price
        report = report + " " + cart.owner.name
        report = report + " " + cart.lines.size
        report = report + " " + cart.total()
        report = report + " " + customer.name
        report = report + " " + customer.email
        report = report + " " + customer.phone
        report = report + " " + customer.id
        report = report + " " + order.id
        report = report + " " + order.total
        report = report + " " + order.date
        report = report + " " + order.customer.id
        report = report + " " + product.sku
        report = report + " " + product.name
        report = report + " " + product.stock
        report = report + " " + product.price
        report = report + " " + cart.owner.name
        report = report + " " + cart.lines.size
        report = report + " " + cart.total()
        report = report + " " + customer.name
        report = report + " " + customer.email
        report = report + " " + customer.phone
        report = report + " " + customer.id
        report = report + " " + order.id
        report = report + " " + order.total
        report = report + " " + order.date
        report = report + " " + order.customer.id
        report = report + " " + product.sku
        report = report + " " + product.name
        report = report + " " + product.stock
        report = report + " " + product.price
        report = report + " " + cart.owner.name
        report = report + " " + cart.lines.size
        report = report + " " + cart.total()
        report = report + " " + customer.name
        report = report + " " + customer.email
        report = report + " " + customer.phone
        report = report + " " + customer.id
        report = report + " " + order.id
        report = report + " " + order.total
        report = report + " " + order.date
        report = report + " " + order.customer.id
        report = report + " " + product.sku
        report = report + " " + product.name
        report = report + " " + product.stock
        report = report + " " + product.price
        report = report + " " + cart.owner.name
        report = report + " " + cart.lines.size
        report = report + " " + cart.total()
        report = report + " " + customer.name
        report = report + " " + customer.email
        report = report + " " + customer.phone
        report = report + " " + customer.id
        report = report + " " + order.id
        report = report + " " + order.total
        report = report + " " + order.date
        report = report + " " + order.customer.id
        report = report + " " + product.sku
        report = report + " " + product.name
        report = report + " " + product.stock
        report = report + " " + product.price
        report = report + " " + cart.owner.name
        report = report + " " + cart.lines.size
        report = report + " " + cart.total()
        report = report + " " + customer.name
        report = report + " " + customer.email
        report = report + " " + customer.phone
        report = report + " " + customer.id
        report = report + " " + order.id
        report = report + " " + order.total
        report = report + " " + order.date
        report = report + " " + order.customer.id
        report = report + " " + product.sku
        report = report + " " + product.name
        report = report + " " + product.stock
        report = report + " " + product.price
        report = report + " " + cart.owner.name
        report = report + " " + cart.lines.size
        report = report + " " + cart.total()
        return report
    }
}

/**
 * The facade in front of the order service.
 *
 * Every member of the class only passes its work on to the service: it is the
 * middle man of the sample.
 */
class OrderFacade {

    /**
     * Registers an order.
     */
    fun register(service: OrderService, order: Order, customer: Customer): Double {
        return service.register(order, customer)
    }

    /**
     * The price of an order.
     */
    fun price(service: OrderService, order: Order, product: Product): Double {
        return service.price(order, product)
    }

    /**
     * Whether the order may be carried out.
     */
    fun check(service: OrderService, order: Order, customer: Customer, product: Product): Boolean {
        return service.check(order, customer, product)
    }

    /**
     * Whether the order may be reserved.
     */
    fun reserve(service: OrderService, order: Order, customer: Customer, product: Product): Boolean {
        return service.reserve(order, customer, product)
    }
}

/**
 * The reporting of the shop.
 *
 * The class carries the same parameters as the service, over and over: the
 * pairs of them are the data clumps of the sample.
 */
class Reporting(private val service: OrderService) {

    /**
     * Registers an order through the service.
     */
    fun register(order: Order, customer: Customer): Double {
        return service.register(order, customer)
    }

    /**
     * A report about an order.
     */
    fun report(order: Order, customer: Customer): String {
        return customer.name + " " + customer.email + " " + order.id
    }

    /**
     * A summary of an order.
     */
    fun summary(order: Order, product: Product): String {
        return product.name + " " + product.sku + " " + order.id
    }
}

/**
 * The checkout of the shop.
 *
 * The class is another client of the order service: the service has many
 * clients, and every one of them wants it to change.
 */
class Checkout(private val service: OrderService) {

    /**
     * Carries an order out.
     */
    fun checkout(order: Order, customer: Customer): Double {
        return service.register(order, customer)
    }

    /**
     * Checks an order.
     */
    fun check(order: Order, customer: Customer, product: Product): Boolean {
        return service.check(order, customer, product)
    }
}
