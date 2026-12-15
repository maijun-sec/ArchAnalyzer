package excessive

/**
 * The target number 1.
 */
class TargetOne {

    fun one(): Int {
        return 1
    }
}

/**
 * The target number 2.
 */
class TargetTwo {

    fun one(): Int {
        return 2
    }
}

/**
 * The target number 3.
 */
class TargetThree {

    fun one(): Int {
        return 3
    }
}

/**
 * The target number 4.
 */
class TargetFour {

    fun one(): Int {
        return 4
    }
}

/**
 * The target number 5.
 */
class TargetFive {

    fun one(): Int {
        return 5
    }
}

/**
 * The target number 6.
 */
class TargetSix {

    fun one(): Int {
        return 6
    }
}

/**
 * The target number 7.
 */
class TargetSeven {

    fun one(): Int {
        return 7
    }
}

/**
 * The target number 8.
 */
class TargetEight {

    fun one(): Int {
        return 8
    }
}

/**
 * The target number 9.
 */
class TargetNine {

    fun one(): Int {
        return 9
    }
}

/**
 * The target number 10.
 */
class TargetTen {

    fun one(): Int {
        return 10
    }
}

/**
 * The target number 11.
 */
class TargetEleven {

    fun one(): Int {
        return 11
    }
}

/**
 * The target number 12.
 */
class TargetTwelve {

    fun one(): Int {
        return 12
    }
}

/**
 * The target number 13.
 */
class TargetThirteen {

    fun one(): Int {
        return 13
    }
}

/**
 * The target number 14.
 */
class TargetFourteen {

    fun one(): Int {
        return 14
    }
}

/**
 * The target number 15.
 */
class TargetFifteen {

    fun one(): Int {
        return 15
    }
}

/**
 * The target number 16.
 */
class TargetSixteen {

    fun one(): Int {
        return 16
    }
}

/**
 * The target number 17.
 */
class TargetSeventeen {

    fun one(): Int {
        return 17
    }
}

/**
 * The target number 18.
 */
class TargetEighteen {

    fun one(): Int {
        return 18
    }
}

/**
 * The target number 19.
 */
class TargetNineteen {

    fun one(): Int {
        return 19
    }
}

/**
 * The target number 20.
 */
class TargetTwenty {

    fun one(): Int {
        return 20
    }
}

/**
 * The target number 21.
 */
class TargetTwentyOne {

    fun one(): Int {
        return 21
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
class Excessive {

    fun toOne(target: TargetOne): Int {
        return target.one()
    }

    fun toTwo(target: TargetTwo): Int {
        return target.one()
    }

    fun toThree(target: TargetThree): Int {
        return target.one()
    }

    fun toFour(target: TargetFour): Int {
        return target.one()
    }

    fun toFive(target: TargetFive): Int {
        return target.one()
    }

    fun toSix(target: TargetSix): Int {
        return target.one()
    }

    fun toSeven(target: TargetSeven): Int {
        return target.one()
    }

    fun toEight(target: TargetEight): Int {
        return target.one()
    }

    fun toNine(target: TargetNine): Int {
        return target.one()
    }

    fun toTen(target: TargetTen): Int {
        return target.one()
    }

    fun toEleven(target: TargetEleven): Int {
        return target.one()
    }

    fun toTwelve(target: TargetTwelve): Int {
        return target.one()
    }

    fun toThirteen(target: TargetThirteen): Int {
        return target.one()
    }

    fun toFourteen(target: TargetFourteen): Int {
        return target.one()
    }

    fun toFifteen(target: TargetFifteen): Int {
        return target.one()
    }

    fun toSixteen(target: TargetSixteen): Int {
        return target.one()
    }

    fun toSeventeen(target: TargetSeventeen): Int {
        return target.one()
    }

    fun toEighteen(target: TargetEighteen): Int {
        return target.one()
    }

    fun toNineteen(target: TargetNineteen): Int {
        return target.one()
    }

    fun toTwenty(target: TargetTwenty): Int {
        return target.one()
    }

    fun toTwentyOne(target: TargetTwentyOne): Int {
        return target.one()
    }
}

/**
 * The client that keeps the excessive class from being a speculative
 * generality: it calls seventeen of the twenty-one members, so that four
 * of them are left uncalled.
 */
class ExcessiveClient {

    fun use(): Int {
        val excessive = Excessive()
        var result = 0
        result = result + excessive.toOne(TargetOne())
        result = result + excessive.toTwo(TargetTwo())
        result = result + excessive.toThree(TargetThree())
        result = result + excessive.toFour(TargetFour())
        result = result + excessive.toFive(TargetFive())
        result = result + excessive.toSix(TargetSix())
        result = result + excessive.toSeven(TargetSeven())
        result = result + excessive.toEight(TargetEight())
        result = result + excessive.toNine(TargetNine())
        result = result + excessive.toTen(TargetTen())
        result = result + excessive.toEleven(TargetEleven())
        result = result + excessive.toTwelve(TargetTwelve())
        result = result + excessive.toThirteen(TargetThirteen())
        result = result + excessive.toFourteen(TargetFourteen())
        result = result + excessive.toFifteen(TargetFifteen())
        result = result + excessive.toSixteen(TargetSixteen())
        result = result + excessive.toSeventeen(TargetSeventeen())
        return result
    }
}
