import { Entity } from './base';

/**
 * An entity of the system that carries a name as well.
 */
export class User extends Entity {
    name: string;

    constructor(id: string, created: number, name: string) {
        super(id, created);
        this.name = name;
    }

    /**
     * The label of the user holds the name and the identifier, and the
     * identifier belongs to the class it inherits from.
     */
    label(): string {
        return this.id + ':' + this.name;
    }
}
