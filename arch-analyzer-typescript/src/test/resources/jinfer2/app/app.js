/**
 * The first of the two types that are handed to the parameter.
 */
export class First {
    /** The state that the reader reads. */
    value = 1;
}

/**
 * The second of the two types that are handed to the parameter.
 */
export class Second {
    /** The state that the reader reads. */
    value = 2;
}

/**
 * The type whose parameter is filled with two different types.
 */
export class App {

    /** Reads the state of the value. */
    run(thing) {
        return thing.value;
    }
}

/**
 * The caller that fills the parameter with two different types.
 */
export class Caller {

    /** Calls the app twice, with a different type each time. */
    call() {
        const app = new App();
        return app.run(new First()) + app.run(new Second());
    }
}
