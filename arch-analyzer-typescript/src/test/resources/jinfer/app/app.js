import { Helper } from '../core/core.js';

/**
 * The type whose parameter carries no type.
 */
export class App {

    /** Reads the state of the helper and calls into it. */
    run(helper) {
        return helper.total + helper.add(3);
    }
}

/**
 * The caller that fills the parameter with a value of a known type.
 */
export class Caller {

    /** Calls the app with a helper. */
    call() {
        const helper = new Helper();
        const app = new App();
        return app.run(helper);
    }
}
