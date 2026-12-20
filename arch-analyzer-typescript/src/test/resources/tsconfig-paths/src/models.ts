/**
 * The type that the alias of the configuration points at.
 *
 * The name of the file is not the name the importers write: they write the
 * alias of the "paths" of the configuration of the project.
 */
export class Model {
    id: string = "";

    label(): string {
        return this.id;
    }
}
