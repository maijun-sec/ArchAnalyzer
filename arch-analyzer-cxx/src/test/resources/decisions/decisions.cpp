// The constructs that are decision points.

int guarded(int value, int other) {
    if (value > 0 && other > 0) {
        return value;
    }
    return other;
}

int chosen(int value) {
    return value > 0 ? 1 : 0;
}

int counted(int value) {
    switch (value) {
    case 1:
        return 10;
    case 2:
        return 20;
    default:
        return 0;
    }
}

int guardedByTry(int value) {
    try {
        if (value < 0) {
            throw value;
        }
        return value;
    } catch (int error) {
        return -1;
    } catch (...) {
        return -2;
    }
}
