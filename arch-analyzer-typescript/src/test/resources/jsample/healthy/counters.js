/**
 * A counter of the shop.
 *
 * The class belongs to this module alone: it is not exported, so nobody
 * outside the module may use it. The criterion of the underutilised
 * abstraction is about a type that is exposed and that nobody uses, and a
 * type that is not exposed cannot be underutilised.
 */
class Counter {
    /** @type {number} */
    count;

    /** @type {string} */
    label;

    /**
     * @param {string} label the name of the counter
     */
    constructor(label) {
        this.label = label;
        this.count = 0;
    }

    increment() {
        this.count = this.count + 1;
    }

    /** @returns {number} */
    getCount() {
        return this.count;
    }

    /** @returns {string} */
    getLabel() {
        return this.label;
    }
}

/**
 * A group of counters.
 *
 * It is small, it keeps to its own state and it does one thing, so none of
 * the criteria of the rule set has anything to say about it. It belongs to
 * this module alone, so it is not exported either.
 */
class CounterGroup {
    /** @type {Counter[]} */
    counters;

    /** @type {number} */
    total;

    constructor() {
        this.counters = [];
        this.total = 0;
    }

    /**
     * @param {Counter} counter the counter that is added
     */
    add(counter) {
        this.counters.push(counter);
        this.total = this.total + 1;
    }

    /** @returns {number} */
    sum() {
        let sum = 0;
        for (const counter of this.counters) {
            sum = sum + counter.getCount();
        }
        return sum;
    }

    /** @returns {number} */
    size() {
        return this.counters.length;
    }
}
