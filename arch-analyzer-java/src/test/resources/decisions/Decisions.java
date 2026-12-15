// The constructs that are decision points.

package decisions;

public class Decisions {

    public int guarded(int value, int other) {
        if (value > 0 && other > 0) {
            return value;
        }
        return other;
    }

    public int chosen(int value) {
        return value > 0 ? 1 : 0;
    }

    public int counted(int value) {
        switch (value) {
            case 1:
                return 10;
            case 2:
                return 20;
            default:
                return 0;
        }
    }

    public int guardedByTry(int value) {
        try {
            if (value < 0) {
                throw new IllegalArgumentException("negative");
            }
            return value;
        } catch (IllegalArgumentException error) {
            return -1;
        } catch (RuntimeException error) {
            return -2;
        }
    }
}
