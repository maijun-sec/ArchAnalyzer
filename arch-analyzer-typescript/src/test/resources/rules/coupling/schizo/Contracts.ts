import { HelperOne, HelperTwo } from './Helpers';

/**
 * The first of the two contracts the schizophrenic class fulfils: it
 * promises to forward the work to a helper.
 */
export interface ContractOne {

    contractOne(helper: HelperOne): number;
}

/**
 * The second contract the schizophrenic class fulfils.
 */
export interface ContractTwo {

    contractTwo(helper: HelperTwo): number;
}
