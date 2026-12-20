/**
 * The ArkTS side of the pair of samples that the cross dialect test
 * compares.
 *
 * A component of ArkTS is written with the keyword "struct". The class
 * carries the same members, the same statements and the same control
 * structures as its TypeScript counterpart, so that every measure that does
 * not depend on the conventions of a language has to come out equal.
 *
 * The sample is given a collaborator, calls into it and reads its state.
 * That is the coupling the two dialects have to count the same way.
 */
export struct Sample {
    counter: number = 0;
    other: number = 0;

    constructor() {
        this.counter = 0;
        this.other = 0;
    }

    run(helper: Helper, first: number, second: number, third: number): number {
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

    step(): void {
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
export struct Helper {
    total: number = 0;

    constructor() {
        this.total = 0;
    }

    add(amount: number): number {
        this.total = this.total + amount;
        return this.total;
    }
}
