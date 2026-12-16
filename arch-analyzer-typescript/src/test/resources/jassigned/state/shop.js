import { Helper, Other } from './helper.js';

/**
 * A class that declares its state in its constructor.
 *
 * <p>The state is not declared as a field of the class: it is put into the
 * class by the constructor, and that is the ordinary way of writing a class
 * in JavaScript. The model holds the state all the same, and the members of
 * the class read it.
 */
export class Shop {

    constructor() {
        this.helper = new Helper();
        this.count = 0;
    }

    /**
     * @returns {number} the total of the helper and the count
     */
    total() {
        return this.helper.total + this.count;
    }

    /**
     * @param {number} amount what is added
     * @returns {number} the total of the helper
     */
    add(amount) {
        return this.helper.add(amount);
    }

    /**
     * Counts one more.
     */
    bump() {
        this.count = this.count + 1;
    }

    /**
     * @returns {number} the count
     */
    getCount() {
        return this.count;
    }
}

/**
 * A class that puts the same type into its state twice.
 */
export class Steady {

    constructor() {
        this.item = new Helper();
        this.item = new Helper();
    }
}

/**
 * A class that puts two types into its state.
 *
 * <p>Nothing says which of the two the state holds, so the state has no
 * type at all.
 */
export class Confused {

    constructor() {
        this.item = new Helper();
        this.item = new Other();
    }
}

/**
 * A class that reads a state it never puts a value into.
 *
 * <p>A comparison reads the state, and it does not put a value into it: a
 * state that no value is ever put into is not a state of the class.
 */
export class Watcher {

    /**
     * @param {number} other the number to compare with
     * @returns {boolean} whether the state is the number
     */
    compare(other) {
        return this.ready === other;
    }
}

/**
 * A class that changes its state in place.
 *
 * <p>The state is there - something is put into it - but the change in
 * place says nothing about what it holds, so the state has no type.
 */
export class OnlyBump {

    /**
     * Counts one more.
     */
    bump() {
        this.value += 1;
    }
}
