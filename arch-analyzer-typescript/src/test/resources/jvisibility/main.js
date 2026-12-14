/**
 * The number of the products that were built.
 *
 * A declaration at the file scope belongs to the file that holds it, and
 * to nothing else, so it is not read from outside that file.
 */
export let built = 0;

/**
 * @param {string} sku the identifier of the product
 * @returns {string} the label of the product
 */
export function labelOf(sku) {
    return sku;
}
