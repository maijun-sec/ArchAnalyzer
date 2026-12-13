package api

import gateway.Gateway
import shop.models.Customer
import shop.models.Order
import shop.services.OrderService

/**
 * The API of the shop.
 *
 * The package depends on the gateway, which is the most unstable package of
 * the project: it is the unstable dependency of the sample.
 */
class Api(private val service: OrderService, private val gateway: Gateway) {

    /**
     * Places an order.
     */
    fun place(order: Order, customer: Customer): Double {
        return service.register(order, customer)
    }

    /**
     * Sends an order out.
     */
    fun send(order: Order): String {
        return gateway.send(order)
    }
}
