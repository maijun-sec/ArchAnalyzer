/**
 * A type that holds data and nothing else.
 *
 * Three public attributes, four accessors and one ordinary member:
 * noa = 3, nom_acc = 4, nom_nonacc = 1 and wmc_sub = 1. The criterion of
 * the rule is noa >= 3 and nom_acc >= 3 and nom_nonacc <= 1 and wmc_sub <= 3.
 */
export class DataCarrier {

    public first: number = 1;

    public second: number = 2;

    public third: number = 3;

    public get firstValue(): number {
        return this.first;
    }

    public get secondValue(): number {
        return this.second;
    }

    public get thirdValue(): number {
        return this.third;
    }

    public get total(): number {
        return this.first + this.second + this.third;
    }

    public describe(): string {
        return "carrier";
    }
}
