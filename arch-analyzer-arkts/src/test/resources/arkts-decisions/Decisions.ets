/**
 * The constructs that are decision points.
 *
 * ArkTS allows only one catch clause beside a try, so the sample of the try
 * holds one catch and its complexity is three and not four.
 */
export class Decisions {

    public guarded(value: number, other: number): number {
        if (value > 0 && other > 0) {
            return value;
        }
        return other;
    }

    public chosen(value: number): number {
        return value > 0 ? 1 : 0;
    }

    public counted(value: number): number {
        switch (value) {
            case 1:
                return 10;
            case 2:
                return 20;
            default:
                return 0;
        }
    }

    public guardedByTry(value: number): number {
        try {
            if (value < 0) {
                throw new Error("negative");
            }
            return value;
        } catch (error) {
            return -1;
        }
    }
}
