/**
 * The core of the reach program.
 *
 * The program holds the twelve features that the two other programs of the
 * audit do not reach: a chain of calls, a group of parameters that travel
 * together, a type that takes its data from another package, two siblings
 * that write the same lines, a member that reads a field of an ancestor, a
 * static member, an attribute that three types read, a function at the scope
 * of the module and a global variable of another package.
 */

import { Settings, budget } from '../config/config.js';


/** The base of the hierarchy: it holds the state that the middle reads. */
export class Base {
    /** The state of the base. */
    protected total = 0;

    /** Reads the state of the base. */
    value(amount: number): number {
        return this.total + amount;
    }
}

/** The middle: it reads the state of its ancestor. */
export class Middle extends Base {
    /** Reads the state of the ancestor. */
    use(amount: number): number {
        return super.total + amount;
    }
}

/** The first of the two twins: they write the same lines. */
export class TwinOne extends Base {
    /** The body that the other twin writes as well. */
    same(amount: number): number {
        let left = amount + 1;
        let right = amount + 2;
        let sum = left + right;
        let total = sum + amount;
        return total;
    }
}

/** The second of the two twins. */
export class TwinTwo extends Base {
    /** The body that the other twin writes as well. */
    same(amount: number): number {
        let left = amount + 1;
        let right = amount + 2;
        let sum = left + right;
        let total = sum + amount;
        return total;
    }
}

/** The registry: three types read its state. */
export class Registry {
    /** The state that three types read. */
    count: number = 0;

    /** Hands the registry over. */
    next() {
        return this;
    }

    /** Reads the state of the registry. */
    read(): number {
        return this.count;
    }
}

/** The first reader of the shared state. */
export class ReaderOne {
    /** Reads the state of the registry. */
    read(registry, settings) {
        return registry.count;
    }
}

/** The second reader of the shared state. */
export class ReaderTwo {
    /** Reads the state of the registry. */
    read(registry, settings) {
        return registry.count;
    }
}

/** The third reader of the shared state. */
export class ReaderThree {
    /** Reads the state of the registry. */
    read(registry, settings) {
        return registry.count;
    }
}

/** The chain: a call made on the result of another call. */
export class Chain {
    /** The chain of calls. */
    run(registry) {
        return registry.next().read();
    }
}

/** The type with the static member. */
export class Tally {
    /** The counter of the type. */
    private static calls: number = 0;

    /** Counts one more. */
    static count(amount) {
        Tally.calls = Tally.calls + amount;
        return Tally.calls;
    }
}

/** The reader of the data of the other package. */
export class Reader {
    /** Reads the rate of the settings and the budget of the other package. */
    read(settings) {
        return settings.rate + budget;
    }
}

/** A function at the scope of the module. */
export function helper(amount) {
    return amount + 1;
}
