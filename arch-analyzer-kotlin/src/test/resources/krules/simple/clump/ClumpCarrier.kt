package clump

/**
 * A type that carries both groups in one signature.
 *
 * It carries the pair Name and Ratio whole and the pair Name and Size whole,
 * so clump_params = 2. The criterion of the rule is clump_params >= 2.
 */
class ClumpCarrier {

    fun carry(name: Name, ratio: Ratio, size: Size) {
        val ignored = name
    }
}
