package plugin

import shop.models.Order

/**
 * The plugin that carries the optional parts of the shop.
 *
 * The package depends on the shop and only the core depends on it: it is the
 * package whose stability the core has to watch.
 */
class Plugin {

    /**
     * Runs the plugin.
     */
    fun run(): String {
        return "plugin"
    }

    /**
     * The price of an order through the plugin.
     */
    fun price(order: Order): Double {
        return order.total
    }
}
