package shop.pricing

import shop.models.Cart
import shop.models.Customer
import shop.models.Line
import shop.models.Product

/**
 * The prices of the shop.
 */
class Pricing {

    /**
     * The price of one line.
     */
    fun priceOf(line: Line): Double {
        return line.price * line.quantity
    }

    /**
     * The price of a product.
     */
    fun priceOfProduct(product: Product): Double {
        return product.price
    }

    /**
     * The discount a customer gets.
     */
    fun discountFor(customer: Customer): Double {
        if (customer.email.isEmpty()) {
            return 0.0
        }
        return 0.1
    }

    /**
     * The price of a whole cart.
     */
    fun priceOfCart(cart: Cart): Double {
        var total = 0.0
        for (line in cart.lines) {
            total = total + priceOf(line)
        }
        return total
    }
}
