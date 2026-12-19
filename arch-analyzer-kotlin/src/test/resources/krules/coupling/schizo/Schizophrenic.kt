package schizo

/**
 * The schizophrenic class.
 *
 * It talks to eleven different types, and the coupling counts the type of
 * the return value as well, so cbo = 12, and it owns no attribute of its
 * own: tcc = 0. It fulfils two contracts, and three client classes use
 * it. The criterion of the rule is
 * tcc < 0.2 and nif > 1 and client_classes > 2.
 */
class Schizophrenic : ContractOne, ContractTwo {

    fun toOne(helper: HelperOne): Int {
        return helper.one()
    }

    fun toTwo(helper: HelperTwo): Int {
        return helper.one()
    }

    fun toThree(helper: HelperThree): Int {
        return helper.one()
    }

    fun toFour(helper: HelperFour): Int {
        return helper.one()
    }

    fun toFive(helper: HelperFive): Int {
        return helper.one()
    }

    fun toSix(helper: HelperSix): Int {
        return helper.one()
    }

    fun toSeven(helper: HelperSeven): Int {
        return helper.one()
    }

    fun toEight(helper: HelperEight): Int {
        return helper.one()
    }

    fun toNine(helper: HelperNine): Int {
        return helper.one()
    }

    fun toTen(helper: HelperTen): Int {
        return helper.one()
    }

    fun toEleven(helper: HelperEleven): Int {
        return helper.one()
    }

    override fun contractOne(helper: HelperOne): Int {
        return helper.one()
    }

    override fun contractTwo(helper: HelperTwo): Int {
        return helper.one()
    }
}

/**
 * The client that keeps the schizophrenic class from being a speculative
 * generality: it calls seven of the eleven members, so that four of them
 * are left uncalled.
 */
class SchizoClient {

    fun use(): Int {
        val schizophrenic = Schizophrenic()
        var result = 0
        result = result + schizophrenic.toOne(HelperOne())
        result = result + schizophrenic.toTwo(HelperTwo())
        result = result + schizophrenic.toThree(HelperThree())
        result = result + schizophrenic.toFour(HelperFour())
        result = result + schizophrenic.toFive(HelperFive())
        result = result + schizophrenic.toSix(HelperSix())
        result = result + schizophrenic.toSeven(HelperSeven())
        return result
    }
}
