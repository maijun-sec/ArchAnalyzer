/**
 * A product of the shop.
 */
export class Product {
    /** @type {string} */
    sku;

    /** @type {number} */
    price;

    /** @type {number} */
    stock;

    /**
     * @param {string} sku the identifier of the product
     * @param {number} price the price of the product
     * @param {number} stock the number of products in stock
     */
    constructor(sku, price, stock) {
        this.sku = sku;
        this.price = price;
        this.stock = stock;
    }

    /** @returns {string} */
    getLabel() {
        return this.sku;
    }

    /** @returns {boolean} */
    inStock() {
        return this.stock > 0;
    }
}

/**
 * A customer of the shop.
 */
export class Customer {
    /** @type {string} */
    name;

    /** @type {string} */
    email;

    /** @type {string} */
    city;

    /** @type {Order[]} */
    orders;

    /** @type {number} */
    credit;

    /**
     * @param {string} name the name of the customer
     * @param {string} email the address of the customer
     * @param {string} city the city of the customer
     * @param {Order[]} orders the orders of the customer
     * @param {number} credit the credit of the customer
     */
    constructor(name, email, city, orders, credit) {
        this.name = name;
        this.email = email;
        this.city = city;
        this.orders = orders;
        this.credit = credit;
    }

    /** @returns {string} */
    getName() {
        return this.name;
    }

    /** @returns {string} */
    getEmail() {
        return this.email;
    }

    /** @returns {string} */
    getCity() {
        return this.city;
    }

    /** @returns {number} */
    getCredit() {
        return this.credit;
    }
}

/**
 * A customer that pays in advance.
 *
 * It inherits the state of a customer and adds a discount of its own.
 */
export class PremiumCustomer extends Customer {
    /** @type {number} */
    discount;

    /**
     * @param {string} name the name of the customer
     * @param {string} email the address of the customer
     * @param {string} city the city of the customer
     * @param {Order[]} orders the orders of the customer
     * @param {number} credit the credit of the customer
     * @param {number} discount the discount of the customer
     */
    constructor(name, email, city, orders, credit, discount) {
        super(name, email, city, orders, credit);
        this.discount = discount;
    }

    /** @returns {number} */
    getDiscount() {
        return this.discount;
    }
}

/**
 * An order of the shop.
 */
export class Order {
    /** @type {Customer} */
    customer;

    /** @type {Product} */
    product;

    /** @type {number} */
    quantity;

    /** @type {number} */
    total;

    /** @type {boolean} */
    paid;

    /**
     * @param {Customer} customer the customer of the order
     * @param {Product} product the product of the order
     * @param {number} quantity the number of products
     */
    constructor(customer, product, quantity) {
        this.customer = customer;
        this.product = product;
        this.quantity = quantity;
        this.total = product.price * quantity;
        this.paid = false;
    }

    recalculate() {
        this.total = this.product.price * this.quantity;
    }
}

/**
 * A basket of a customer.
 *
 * It carries the state of the basket and hands it out again, which is what
 * makes it a data class.
 */
export class Basket {
    /** @type {string[]} */
    items;

    /** @type {number} */
    total;

    /** @type {string} */
    owner;

    /** @returns {string[]} */
    getItems() {
        return this.items;
    }

    /** @returns {number} */
    getTotal() {
        return this.total;
    }
}
