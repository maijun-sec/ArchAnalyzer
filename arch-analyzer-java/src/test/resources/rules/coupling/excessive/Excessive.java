package rules.coupling.excessive;

/**
 * The excessively coupled class.
 *
 * It talks to twenty-one different types: cbo = 21. The criterion of the
 * rule is cbo > 20. The class is a schizophrenic class as well, because
 * it owns no attribute and couples to more than ten types.
 */
public class Excessive {

    public int toOne(TargetOne target) {
        return target.one();
    }

    public int toTwo(TargetTwo target) {
        return target.one();
    }

    public int toThree(TargetThree target) {
        return target.one();
    }

    public int toFour(TargetFour target) {
        return target.one();
    }

    public int toFive(TargetFive target) {
        return target.one();
    }

    public int toSix(TargetSix target) {
        return target.one();
    }

    public int toSeven(TargetSeven target) {
        return target.one();
    }

    public int toEight(TargetEight target) {
        return target.one();
    }

    public int toNine(TargetNine target) {
        return target.one();
    }

    public int toTen(TargetTen target) {
        return target.one();
    }

    public int toEleven(TargetEleven target) {
        return target.one();
    }

    public int toTwelve(TargetTwelve target) {
        return target.one();
    }

    public int toThirteen(TargetThirteen target) {
        return target.one();
    }

    public int toFourteen(TargetFourteen target) {
        return target.one();
    }

    public int toFifteen(TargetFifteen target) {
        return target.one();
    }

    public int toSixteen(TargetSixteen target) {
        return target.one();
    }

    public int toSeventeen(TargetSeventeen target) {
        return target.one();
    }

    public int toEighteen(TargetEighteen target) {
        return target.one();
    }

    public int toNineteen(TargetNineteen target) {
        return target.one();
    }

    public int toTwenty(TargetTwenty target) {
        return target.one();
    }

    public int toTwentyOne(TargetTwentyOne target) {
        return target.one();
    }
}

/**
 * The client that keeps the excessive class from being a speculative
 * generality: it calls seventeen of the twenty-one members, so that four
 * of them are left uncalled.
 */
class ExcessiveClient {

    public int use() {
        Excessive excessive = new Excessive();
        int result = 0;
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
