package data

/**
 * A type that holds data and nothing else.
 *
 * Three public attributes, three accessors and one ordinary member:
 * noa = 3, nom_acc = 3, nom_nonacc = 2 and wmc_sub = 2. The criterion of
 * the rule is noa >= 3 and nom_acc >= 3 and nom_nonacc <= 2 and
 * wmc_sub <= 3.
 */
class DataCarrier {

    val first: Int = 1

    val second: Int = 2

    val third: Int = 3

    fun describe(): String {
        return "carrier"
    }
}
