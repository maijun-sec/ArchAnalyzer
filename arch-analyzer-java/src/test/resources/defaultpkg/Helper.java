/**
 * A collaborator of the sample, in the default package.
 *
 * <p>It is in the default package on purpose: the package has no name, and
 * the model has to give its types one anyway.
 */
class Helper {

    private int total;

    int add(int amount) {
        total = total + amount;
        return total;
    }

    int getTotal() {
        return total;
    }
}
