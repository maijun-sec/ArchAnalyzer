/**
 * The JavaScript side of the pair of samples that the cross language test
 * compares.
 *
 * The class carries the same members, the same statements and the same
 * control structures as its TypeScript counterpart, so that every measure that
 * does not depend on the conventions of a language has to come out equal.
 *
 * The sample is given a collaborator, calls into it and reads its state.
 * That is the coupling the two languages have to count the same way.
 */
export class Sample {
    counter = 0;
    other = 0;

    constructor() {
        this.counter = 0;
        this.other = 0;
    }

    run(helper, first, second, third) {
        let result = 0;
        if (first > 0) {
            if (second > 0) {
                result = first + second;
            } else {
                result = first - second;
            }
        } else {
            result = 0;
        }
        result = result + this.counter;
        result = result + helper.add(third);
        result = result + helper.total;
        return result;
    }

    step() {
        this.counter = this.counter + 1;
    }
}

/**
 * The collaborator of the sample: the type the sample calls into and whose
 * state it reads.
 *
 * It stands in the file of the sample, so that both sides of the pair hold the
 * same two types in one file.
 */
export class Helper {
    total = 0;

    constructor() {
        this.total = 0;
    }

    add(amount) {
        this.total = this.total + amount;
        return this.total;
    }
}
