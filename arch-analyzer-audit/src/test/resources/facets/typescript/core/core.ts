/**
 * The core of the facets program.
 *
 * The program holds the facets that the three other programs of the audit do
 * not reach: an accessor, a member that a type overrides, an import that
 * nothing uses, a type that is abstract, a type that is an alias, a type whose
 * data the other package reads and a pair of parameters that travel together.
 */

import { List } from 'lodash';


/** The type with the accessor: it reads its own state and nothing else. */
export class Holder {
    /** The state of the type. */
    private _value = 0;

    /** Reads the state of the type: it is an accessor. */
    get value(): number {
        return this._value;
    }
}

/** The base of the hierarchy: the type that derives from it overrides its member. */
export class Base {
    /** Describes the type. */
    describe(): string {
        return 'base';
    }
}

/** The type that overrides the member of its base. */
export class Derived extends Base {
    /** Describes the type. */
    describe(): string {
        return 'derived';
    }
}

/** The type that holds the data that the other package reads. */
export class Helper {
    /** The first attribute that the readers read. */
    one = 1;

    /** The second attribute that the readers read. */
    two = 2;

    /** The third attribute that the readers read. */
    three = 3;
}

/** The second type of the pair of parameters that travel together. */
export class Counter {
    /** The state of the counter. */
    count = 0;
}

/** The type that is abstract in the language that has abstract classes. */
export class Sketch {
    /** The state of the sketch. */
    mark = 0;
}

/** The type that is an alias in the language that has type aliases. */
export type Alias = {
    /** The state of the alias. */
    value: number;
};
