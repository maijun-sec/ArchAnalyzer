/**
 * The constructs that are decision points.
 */
class Decisions {

    guarded(value, other) {
        if (value > 0 && other > 0) {
            return value;
        }
        return other;
    }

    chosen(value) {
        return value > 0 ? 1 : 0;
    }

    counted(value) {
        switch (value) {
            case 1:
                return 10;
            case 2:
                return 20;
            default:
                return 0;
        }
    }

    guardedByTry(value) {
        try {
            if (value < 0) {
                throw new Error("negative");
            }
            return value;
        } catch (error) {
            return -1;
        } catch (other) {
            return -2;
        }
    }
}
