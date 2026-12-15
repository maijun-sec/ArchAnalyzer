import { Counter, Helper } from '../core/core';

/** The first of the three readers: they take the same pair of parameters. */
export class ReaderOne {
    /** Reads the state of the helper of the other package. */
    read(helper: Helper, counter: Counter): number {
        return helper.one + helper.two + helper.three;
    }
}

/** The second of the three readers. */
export class ReaderTwo {
    /** Reads the state of the helper of the other package. */
    read(helper: Helper, counter: Counter): number {
        return helper.one + helper.two + helper.three;
    }
}

/** The third of the three readers. */
export class ReaderThree {
    /** Reads the state of the helper of the other package. */
    read(helper: Helper, counter: Counter): number {
        return helper.one + helper.two + helper.three;
    }
}

/** The caller that fills the parameters of the readers. */
export class Caller {
    /** Calls the three readers with a helper and with a counter. */
    call(): number {
        const helper = new Helper();
        const counter = new Counter();
        const one = new ReaderOne();
        const two = new ReaderTwo();
        const three = new ReaderThree();
        return one.read(helper, counter)
            + two.read(helper, counter)
            + three.read(helper, counter);
    }
}
