package app

import api.Api
import core.Core
import gateway.Gateway
import shop.models.Customer
import shop.services.OrderService
import shop.models.Customer
import shop.models.Order

/**
 * The version of the application.
 *
 * A top level property: it belongs to no class, only to the file it is
 * written in.
 */
val applicationVersion: String = "1.0.0"

/**
 * The greeting of the application.
 *
 * A top level function.
 */
fun greeting(name: String): String {
    return "Hello, " + name
}

/**
 * The shape of a notification the application sends.
 */
sealed class Notification {

    /**
     * A notification that is sent by mail.
     */
    class Email(val address: String, val subject: String) : Notification()

    /**
     * A notification that is sent by text message.
     */
    class Sms(val number: String, val body: String) : Notification()
}

/**
 * Something that can be notified.
 */
interface Notifier {

    /**
     * Sends a message.
     */
    fun notify(message: String)
}

/**
 * The archive of the application.
 *
 * Nothing implements the interface and nobody calls it: it is provided in
 * advance and never used.
 */
interface Archive {

    /**
     * Puts something into the archive.
     */
    fun archive(key: String)
}

/**
 * The registry of the application.
 *
 * A singleton: the object declaration of the language.
 */
object Registry {

    private val entries: MutableMap<String, String> = mutableMapOf()

    /**
     * Puts an entry into the registry.
     */
    fun register(key: String, value: String) {
        entries[key] = value
    }

    /**
     * The value of an entry.
     */
    fun lookup(key: String): String {
        return entries.getOrElse(key) { "" }
    }
}

/**
 * The description of an order.
 *
 * An extension function: it adds a method to a class that it does not
 * change.
 */
fun Order.describe(): String {
    return "order " + id + " of " + total
}

/**
 * The notifier that writes into the registry.
 */
class EmailNotifier(private val registry: Registry) : Notifier {

    override fun notify(message: String) {
        registry.register("notification", message)
    }
}

/**
 * The entry point of the application.
 */
class Application internal constructor(private val registry: Registry, private val api: Api,
                            private val core: Core) {

    companion object {

        /**
         * Builds an application.
         */
        fun create(): Application {
            return Application(Registry, Api(OrderService(), Gateway()), Core())
        }

        /**
         * Builds an application of a given version.
         */
        fun of(version: String): Application {
            return Application(Registry, Api(OrderService(), Gateway()))
        }

        /**
         * The name of the application.
         */
        fun name(): String {
            return "shop"
        }
    }

    private var started: Boolean = false

    /**
     * Starts the application.
     */
    fun start(): Boolean {
        started = true
        return started
    }

    /**
     * The customer that greets the application.
     */
    fun greet(customer: Customer): String {
        return greeting(customer.name)
    }

    /**
     * Places an order through the API.
     */
    fun place(order: Order, customer: Customer): Double {
        return api.place(order, customer)
    }
}
