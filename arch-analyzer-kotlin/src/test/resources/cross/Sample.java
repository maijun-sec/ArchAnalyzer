package cross;

/**
 * The Java side of the pair of samples that the cross language test compares.
 *
 * <p>The class carries the same members, the same statements and the same
 * control structures as its Kotlin counterpart, so that every measure that
 * does not depend on the conventions of a language has to come out equal.
 *
 * <p>The accessors of the state are written down here, because the compiler
 * of Java writes none for a field, while the compiler of Kotlin writes one
 * for every property. The two models therefore hold the same members.
 *
 * <p>The sample is given a collaborator, calls into it and reads its state.
 * That is the coupling the two languages have to count the same way.
 */
public class Sample {

    private int counter;
    private int other;

    public Sample() {
        counter = 0;
        other = 0;
    }

    public int getCounter() {
        return counter;
    }

    public void setCounter(int counter) {
        this.counter = counter;
    }

    public int getOther() {
        return other;
    }

    public void setOther(int other) {
        this.other = other;
    }

    public int run(Helper helper, int first, int second, int third) {
        int result = 0;
        if (first > 0) {
            if (second > 0) {
                result = first + second;
            } else {
                result = first - second;
            }
        } else {
            result = 0;
        }
        result = result + counter;
        result = result + helper.add(third);
        result = result + helper.total;
        return result;
    }

    public void step() {
        counter = counter + 1;
    }
}

/**
 * The collaborator of the sample: the type the sample calls into and whose
 * state it reads.
 *
 * <p>It stands in the file of the sample, so that both sides of the pair hold
 * the same two types in one file.
 */
class Helper {

    int total;

    public Helper() {
        total = 0;
    }

    public int getTotal() {
        return total;
    }

    public void setTotal(int total) {
        this.total = total;
    }

    public int add(int amount) {
        total = total + amount;
        return total;
    }
}
