/**
 * The TypeScript half of the mixed project.
 *
 * A project of ArkTS may hold TypeScript files next to the files of the
 * language, and a type that is written in one of them is a type of the
 * project like any other: it counts, it is coupled to, and the edges of the
 * model reach it.
 */
export class Pricing {
    private rate: number;

    constructor(rate: number) {
        this.rate = rate;
    }

    priceOf(quantity: number): number {
        return quantity * this.rate;
    }

    rateOf(): number {
        return this.rate;
    }
}
