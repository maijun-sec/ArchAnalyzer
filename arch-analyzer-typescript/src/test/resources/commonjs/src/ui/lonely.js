const { Order } = require('../domain/order');

/**
 * The page that reaches nothing of the order.
 */
class Lonely {
    render() {
        return 1;
    }
}

module.exports = { Lonely };
