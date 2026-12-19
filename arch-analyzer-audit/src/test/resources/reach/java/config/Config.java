package config;

/**
 * The settings of the program: the other package reads its state.
 */
public class Settings {

    /** The rate that the other package reads. */
    public int rate;
}

/**
 * The third twin: it is in the other package, so the two packages write the
 * same lines.
 */
class TwinThree {

    /** The body that the other twin writes as well. */
    public int same(int amount) {
        int left = amount + 1;
        int right = amount + 2;
        int sum = left + right;
        int total = sum + amount;
        return total;
    }
}
