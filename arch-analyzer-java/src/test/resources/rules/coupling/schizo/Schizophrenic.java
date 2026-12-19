package rules.coupling.schizo;

/**
 * The schizophrenic class.
 *
 * It talks to eleven different types and owns no attribute of its own:
 * cbo = 11 and tcc = 0. It fulfils two contracts, and three client
 * classes use it. The criterion of the rule is
 * tcc < 0.2 and nif > 1 and client_classes > 2.
 */
public class Schizophrenic implements ContractOne, ContractTwo {

    public int toOne(HelperOne helper) {
        return helper.one();
    }

    public int toTwo(HelperTwo helper) {
        return helper.one();
    }

    public int toThree(HelperThree helper) {
        return helper.one();
    }

    public int toFour(HelperFour helper) {
        return helper.one();
    }

    public int toFive(HelperFive helper) {
        return helper.one();
    }

    public int toSix(HelperSix helper) {
        return helper.one();
    }

    public int toSeven(HelperSeven helper) {
        return helper.one();
    }

    public int toEight(HelperEight helper) {
        return helper.one();
    }

    public int toNine(HelperNine helper) {
        return helper.one();
    }

    public int toTen(HelperTen helper) {
        return helper.one();
    }

    public int toEleven(HelperEleven helper) {
        return helper.one();
    }

    @Override
    public int contractOne(HelperOne helper) {
        return helper.one();
    }

    @Override
    public int contractTwo(HelperTwo helper) {
        return helper.one();
    }
}

/**
 * The client that keeps the schizophrenic class from being a speculative
 * generality: it calls seven of the eleven members, so that four of them
 * are left uncalled.
 */
class SchizoClient {

    public int use() {
        Schizophrenic schizophrenic = new Schizophrenic();
        int result = 0;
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
