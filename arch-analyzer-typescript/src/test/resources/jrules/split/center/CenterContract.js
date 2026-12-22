/**
 * The contract of the schizophrenic module.
 *
 * JavaScript has no abstraction, so the contract is a class like any other and
 * the abstraction of the module is zero: the criterion of the stable abstraction
 * principle holds on the module as well.
 *
 * The five callers use the contract, so it is not a type nobody reaches.
 */
export class CenterContract {

    /** The member that every implementation of the contract has to offer. */
    contract() {
        return 1;
    }
}
