import * as helpers from 'lodash';
import './ledger.css';
import { Logger } from './logger';

/**
 * The ledger of the day.
 *
 * The import of Logger is only mentioned here, in a comment, and a name that
 * is mentioned in a comment counts as used. The namespace import binds names
 * that cannot be enumerated, and the import of the stylesheet binds no name
 * at all, so neither of them is reported.
 */
export class Ledger {
    entries(): number {
        return 0;
    }
}
