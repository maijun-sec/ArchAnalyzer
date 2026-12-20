import { Model } from '@app/models';

/**
 * The service that reaches the model through the alias.
 *
 * The import names an alias of the configuration of the project, so it is
 * the import of a file of the project and not a name nobody can resolve.
 */
export class Service {
    model: Model = new Model();

    label(): string {
        return this.model.label();
    }
}
