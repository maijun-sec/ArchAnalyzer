/**
 * A file with a syntax error in it.
 *
 * The compiler cannot read it, so the frontend has to say so and leave the
 * rest of the project alone.
 */
export class Broken {
    broken(: ) {
    }
}
