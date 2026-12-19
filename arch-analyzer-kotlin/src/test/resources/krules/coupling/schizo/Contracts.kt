package schizo

/**
 * The first of the two contracts the schizophrenic class fulfils: it
 * promises to forward the work to a helper.
 */
interface ContractOne {

    fun contractOne(helper: HelperOne): Int
}

/**
 * The second contract the schizophrenic class fulfils.
 */
interface ContractTwo {

    fun contractTwo(helper: HelperTwo): Int
}
