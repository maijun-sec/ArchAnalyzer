package core;

/**
 * The Java side of the system that spans two languages.
 *
 * <p>The class carries the same name as the TypeScript side of the pair, so
 * that a run that covers both languages has to give every language a
 * namespace of its own: a model that holds two types of the same name
 * measures neither of them.
 */
public class Service {

    private int counter;

    public int run(int first, int second) {
        if (first > 0) {
            return first + second;
        }
        counter = counter + 1;
        return counter;
    }
}
