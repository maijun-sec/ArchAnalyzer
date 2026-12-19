package rules.coupling.schizo;

/**
 * The first of the two contracts the schizophrenic class fulfils: it
 * promises to forward the work to a helper.
 */
interface ContractOne {

    int contractOne(HelperOne helper);
}

/**
 * The second contract the schizophrenic class fulfils.
 */
interface ContractTwo {

    int contractTwo(HelperTwo helper);
}
