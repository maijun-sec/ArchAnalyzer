package rules.simple.data;

/**
 * The sample of the data class criterion.
 *
 * Four attributes, four accessors and one member that reads three of them:
 * noa = 4, nom_acc = 4, nom_nonacc = 1 and wmc_sub = 1. The criterion of
 * the rule is noa >= 3 and nom_acc >= 4 and nom_nonacc <= 2 and wmc_sub <= 3,
 * so this class is a data class.
 */
public class DataCarrier {

    private final int width;

    private final int height;

    private final int depth;

    private final int weight;

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getDepth() {
        return depth;
    }

    public int getWeight() {
        return weight;
    }

    /** Not an accessor: it reads three attributes and not one. */
    public int getVolume() {
        return width * height * depth;
    }
}
