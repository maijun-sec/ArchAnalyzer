import { HelperOne, HelperTwo, HelperThree, HelperFour, HelperFive,
             HelperSix, HelperSeven, HelperEight, HelperNine, HelperTen,
             HelperEleven } from './Helpers';
import { ContractOne, ContractTwo } from './Contracts';

/**
 * The schizophrenic class.
 *
 * It talks to eleven different types, and the coupling counts the type of
 * the return value as well, so cbo = 12, and it owns no attribute of its
 * own: tcc = 0. It fulfils two contracts, and three client classes use
 * it. The criterion of the rule is
 * tcc < 0.2 and nif > 1 and client_classes > 2.
 */
export class Schizophrenic implements ContractOne, ContractTwo {

    public toOne(helper: HelperOne): number {
        return helper.one();
    }

    public toTwo(helper: HelperTwo): number {
        return helper.one();
    }

    public toThree(helper: HelperThree): number {
        return helper.one();
    }

    public toFour(helper: HelperFour): number {
        return helper.one();
    }

    public toFive(helper: HelperFive): number {
        return helper.one();
    }

    public toSix(helper: HelperSix): number {
        return helper.one();
    }

    public toSeven(helper: HelperSeven): number {
        return helper.one();
    }

    public toEight(helper: HelperEight): number {
        return helper.one();
    }

    public toNine(helper: HelperNine): number {
        return helper.one();
    }

    public toTen(helper: HelperTen): number {
        return helper.one();
    }

    public toEleven(helper: HelperEleven): number {
        return helper.one();
    }

    public contractOne(helper: HelperOne): number {
        return helper.one();
    }

    public contractTwo(helper: HelperTwo): number {
        return helper.one();
    }

}

/**
 * The client that keeps the schizophrenic class from being a speculative
 * generality: it calls seven of the eleven members, so that four of them
 * are left uncalled.
 */
class SchizoClient {

    public use(): number {
        const schizophrenic = new Schizophrenic();
        let result = 0;
        result = result + schizophrenic.toOne(new HelperOne());
        result = result + schizophrenic.toTwo(new HelperTwo());
        result = result + schizophrenic.toThree(new HelperThree());
        result = result + schizophrenic.toFour(new HelperFour());
        result = result + schizophrenic.toFive(new HelperFive());
        result = result + schizophrenic.toSix(new HelperSix());
        result = result + schizophrenic.toSeven(new HelperSeven());
        return result;
    }
}
