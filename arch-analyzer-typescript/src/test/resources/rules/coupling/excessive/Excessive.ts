
/**
 * The target number 1.
 */
export class TargetOne {

    public one(): number {
        return 1;
    }
}

/**
 * The target number 2.
 */
export class TargetTwo {

    public one(): number {
        return 2;
    }
}

/**
 * The target number 3.
 */
export class TargetThree {

    public one(): number {
        return 3;
    }
}

/**
 * The target number 4.
 */
export class TargetFour {

    public one(): number {
        return 4;
    }
}

/**
 * The target number 5.
 */
export class TargetFive {

    public one(): number {
        return 5;
    }
}

/**
 * The target number 6.
 */
export class TargetSix {

    public one(): number {
        return 6;
    }
}

/**
 * The target number 7.
 */
export class TargetSeven {

    public one(): number {
        return 7;
    }
}

/**
 * The target number 8.
 */
export class TargetEight {

    public one(): number {
        return 8;
    }
}

/**
 * The target number 9.
 */
export class TargetNine {

    public one(): number {
        return 9;
    }
}

/**
 * The target number 10.
 */
export class TargetTen {

    public one(): number {
        return 10;
    }
}

/**
 * The target number 11.
 */
export class TargetEleven {

    public one(): number {
        return 11;
    }
}

/**
 * The target number 12.
 */
export class TargetTwelve {

    public one(): number {
        return 12;
    }
}

/**
 * The target number 13.
 */
export class TargetThirteen {

    public one(): number {
        return 13;
    }
}

/**
 * The target number 14.
 */
export class TargetFourteen {

    public one(): number {
        return 14;
    }
}

/**
 * The target number 15.
 */
export class TargetFifteen {

    public one(): number {
        return 15;
    }
}

/**
 * The target number 16.
 */
export class TargetSixteen {

    public one(): number {
        return 16;
    }
}

/**
 * The target number 17.
 */
export class TargetSeventeen {

    public one(): number {
        return 17;
    }
}

/**
 * The target number 18.
 */
export class TargetEighteen {

    public one(): number {
        return 18;
    }
}

/**
 * The target number 19.
 */
export class TargetNineteen {

    public one(): number {
        return 19;
    }
}

/**
 * The target number 20.
 */
export class TargetTwenty {

    public one(): number {
        return 20;
    }
}

/**
 * The target number 21.
 */
export class TargetTwentyOne {

    public one(): number {
        return 21;
    }
}

/**
 * The excessively coupled class.
 *
 * It talks to twenty-one different types, and the coupling counts the type
 * of the return value as well, so cbo = 22. The criterion of the rule is
 * cbo > 20. The class is a schizophrenic class as well, because it owns no
 * attribute and couples to more than ten types.
 */
export class Excessive {

    public toOne(target: TargetOne): number {
        return target.one();
    }

    public toTwo(target: TargetTwo): number {
        return target.one();
    }

    public toThree(target: TargetThree): number {
        return target.one();
    }

    public toFour(target: TargetFour): number {
        return target.one();
    }

    public toFive(target: TargetFive): number {
        return target.one();
    }

    public toSix(target: TargetSix): number {
        return target.one();
    }

    public toSeven(target: TargetSeven): number {
        return target.one();
    }

    public toEight(target: TargetEight): number {
        return target.one();
    }

    public toNine(target: TargetNine): number {
        return target.one();
    }

    public toTen(target: TargetTen): number {
        return target.one();
    }

    public toEleven(target: TargetEleven): number {
        return target.one();
    }

    public toTwelve(target: TargetTwelve): number {
        return target.one();
    }

    public toThirteen(target: TargetThirteen): number {
        return target.one();
    }

    public toFourteen(target: TargetFourteen): number {
        return target.one();
    }

    public toFifteen(target: TargetFifteen): number {
        return target.one();
    }

    public toSixteen(target: TargetSixteen): number {
        return target.one();
    }

    public toSeventeen(target: TargetSeventeen): number {
        return target.one();
    }

    public toEighteen(target: TargetEighteen): number {
        return target.one();
    }

    public toNineteen(target: TargetNineteen): number {
        return target.one();
    }

    public toTwenty(target: TargetTwenty): number {
        return target.one();
    }

    public toTwentyOne(target: TargetTwentyOne): number {
        return target.one();
    }

}

/**
 * The client that keeps the excessive class from being a speculative
 * generality: it calls seventeen of the twenty-one members, so that four
 * of them are left uncalled.
 */
class ExcessiveClient {

    public use(): number {
        const excessive = new Excessive();
        let result = 0;
        result = result + excessive.toOne(new TargetOne());
        result = result + excessive.toTwo(new TargetTwo());
        result = result + excessive.toThree(new TargetThree());
        result = result + excessive.toFour(new TargetFour());
        result = result + excessive.toFive(new TargetFive());
        result = result + excessive.toSix(new TargetSix());
        result = result + excessive.toSeven(new TargetSeven());
        result = result + excessive.toEight(new TargetEight());
        result = result + excessive.toNine(new TargetNine());
        result = result + excessive.toTen(new TargetTen());
        result = result + excessive.toEleven(new TargetEleven());
        result = result + excessive.toTwelve(new TargetTwelve());
        result = result + excessive.toThirteen(new TargetThirteen());
        result = result + excessive.toFourteen(new TargetFourteen());
        result = result + excessive.toFifteen(new TargetFifteen());
        result = result + excessive.toSixteen(new TargetSixteen());
        result = result + excessive.toSeventeen(new TargetSeventeen());
        return result;
    }
}
