const { Order } = require('../domain/order');

/**
 * The page that builds an order.
 */
class Page {
    render() {
        const order = new Order();
        return order.total();
    }
}

module.exports = { Page };
