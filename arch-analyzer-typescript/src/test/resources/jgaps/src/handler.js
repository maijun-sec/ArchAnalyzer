/**
 * The page that holds a private field that holds a function.
 */
class HandlerPage {
    #handler = (value) => value;

    render() {
        const handler = this.#handler;
        return handler(1);
    }
}

export { HandlerPage };
