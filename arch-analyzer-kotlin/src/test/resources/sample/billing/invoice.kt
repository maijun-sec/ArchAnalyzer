package billing.invoice

import shop.models.Customer
import shop.models.Order
import shop.models.Product
import shop.services.OrderService

/**
 * The invoice of an order.
 *
 * The class lives in its own directory and reaches into the state of the
 * shop, which is what makes the directory depend on the shop.
 */
class InvoiceService(private val service: OrderService) {

    private var issued: Int = 0

    /**
     * Whether the order may be invoiced.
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
        return good
    }

    /**
     * The invoice of an order.
     */
    fun invoice(order: Order, customer: Customer): String {
        var text = "invoice for " + customer.name
        text = text + " " + service.register(order, customer)
        text = text + " (" + customer.email + ")"
        text = text + " order " + order.id
        text = text + " total " + order.total
        issued = issued + 1
        return text
    }

    /**
     * The invoices that were written so far.
     */
    fun issued(): Int {
        return issued
    }
}
