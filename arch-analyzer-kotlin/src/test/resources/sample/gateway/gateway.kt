package gateway

import shop.models.Order

/**
 * The gateway that talks to the outside world.
 *
 * The package depends on the shop and nothing depends on it: it is the
 * unstable package of the sample.
 */
class Gateway {

    /**
     * Sends an order out.
     */
    fun send(order: Order): String {
        return "sent " + order.id
    }
}
