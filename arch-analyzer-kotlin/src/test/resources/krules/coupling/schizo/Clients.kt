package schizo

/**
 * The second client of the schizophrenic class: it calls the three members
 * that the first client leaves alone.
 */
class SchizoClientTwo {

    fun use(): Int {
        val schizophrenic = Schizophrenic()
        var result = 0
        result = result + schizophrenic.toEight(HelperEight())
        result = result + schizophrenic.toNine(HelperNine())
        result = result + schizophrenic.toTen(HelperTen())
        return result
    }
}

/**
 * The third client of the schizophrenic class: it calls the last member
 * that the first two clients leave alone.
 */
class SchizoClientThree {

    fun use(): Int {
        val schizophrenic = Schizophrenic()
        var result = 0
        result = result + schizophrenic.toEleven(HelperEleven())
        return result
    }
}
