/**
 * The core of the shapes program.
 *
 * The same program as in the other seven languages: a hierarchy of three types, a
 * contract and the type that keeps it, an enumeration, the counter of the module,
 * a recursion and two members with the same body.
 */

/** The counter of the module. */
export let total = 0;

/** The base of the hierarchy: it is abstract and it holds the state. */
export abstract class Base {
    /** The state of the base. */
    protected seed: number = 0;

    /** Reads the state of the base: it is an accessor. */
    value(): number {
        return this.seed;
    }
}

/** The middle of the hierarchy. */
export class Middle extends Base {
    /** Doubles the value of the base. */
    twice(): number {
        return this.value() * 2;
    }
}

/** The leaf of the hierarchy. */
export class Leaf extends Middle {
    /** Quadruples the value of the base. */
    quad(): number {
        return this.twice() * 2;
    }
}

/** A contract. */
export interface Contract {
    /** The operation of the contract. */
    contract(): number;
}

/** The type that keeps the contract. */
export class ContractImpl implements Contract {
    /** Keeps the contract. */
    contract(): number {
        return 7;
    }
}

/** An enumeration. */
export enum Color {
    /** The first colour. */
    Red,
    /** The second colour. */
    Green,
    /** The third colour. */
    Blue
}

/** The counter of the module. */
export class Counter {
    /** Counts one more. */
    bump(): number {
        total = total + 1;
        return total;
    }
}

/** The recursion. */
export class Recur {
    /** The factorial: the member calls itself. */
    fact(n: number): number {
        if (n <= 1) {
            return 1;
        }
        return n * this.fact(n - 1);
    }
}

/** The type with two members of the same body. */
export class Twin {
    /** The first one. */
    one(): number {
        let a = 1;
        let b = 2;
        let c = 3;
        let d = 4;
        let e = 5;
        return a + b + c + d + e;
    }

    /** The second one: the same body as the first one. */
    two(): number {
        let a = 1;
        let b = 2;
        let c = 3;
        let d = 4;
        let e = 5;
        return a + b + c + d + e;
    }
}