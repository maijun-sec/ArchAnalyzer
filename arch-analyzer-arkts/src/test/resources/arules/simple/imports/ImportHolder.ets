import { Thing } from './Thing';

/**
 * A type that imports a name it never uses.
 *
 * The name of the import is not mentioned in the file, so the file has one
 * unused import. The criterion of the rule is unused_imports >= 1.
 */
export class ImportHolder {

    public value: number = 1;
}
