import { Counter, Echo } from '../core/core.js';

/**
 * The type whose parameter nobody can tell.
 */
export class App {

    /** Calls into the counter. */
    use(thing) {
        return thing.bump();
    }
}

/**
 * The caller that hands over the counter.
 */
export class First {

    /** Calls the app with the counter. */
    call() {
        const app = new App();
        return app.use(new Counter());
    }
}

/**
 * The caller that hands over the other type.
 */
export class Second {

    /** Calls the app with the other type. */
    call() {
        const app = new App();
        return app.use(new Echo());
    }
}
