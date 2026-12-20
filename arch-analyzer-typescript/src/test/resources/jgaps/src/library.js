/**
 * The page that takes a name out of an object that belongs to a library.
 */
class LibraryPage {
    constructor(library) {
        this.library = library;
    }

    render() {
        const { bold } = this.library;
        return bold('x');
    }
}

export { LibraryPage };
