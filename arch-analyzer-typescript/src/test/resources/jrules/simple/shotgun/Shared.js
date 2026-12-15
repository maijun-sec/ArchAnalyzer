/**
 * A type whose attributes are read all over the place.
 *
 * Three attributes, and two of them are read by three other types: noa = 3
 * and shared_attributes = 2. The criterion of the rule is
 * shared_attributes >= 2 and noa >= 3.
 */
export class Shared {

    /** @type {number} */
    first = 1;

    /** @type {number} */
    second = 2;

    /** @type {number} */
    third = 3;
}
