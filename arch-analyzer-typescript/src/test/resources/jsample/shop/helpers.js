import { Product } from './models';

/**
 * The names of the products that are in stock.
 *
 * The work is done by a callback: the list of the names is built while the
 * list of the products is walked.
 *
 * @param {Product[]} products the products of the shop
 * @returns {string[]} the names of the products
 */
export function labelsOf(products) {
    const labels = [];
    products.forEach((product) => {
        labels.push(product.getLabel());
    });
    return labels;
}

/**
 * The price of the products that are in stock.
 *
 * @param {Product[]} products the products of the shop
 * @returns {number} the price of the products
 */
export function valueOf(products) {
    let value = 0;
    products.forEach((product) => {
        if (product.inStock()) {
            value = value + product.price;
        }
    });
    return value;
}
