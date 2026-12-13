/**
 * The state that every entity of the system carries.
 */
export class Entity {
    id: string;
    created: number;

    constructor(id: string, created: number) {
        this.id = id;
        this.created = created;
    }

    describe(): string {
        return this.id;
    }
}
