// The shapes of C++ that the model had no place for.

// An enumeration. Its constants are the state of the enumeration.
enum Color {
    RED,
    GREEN
};

// A class with a static data member, a member variable and a constant.
class Counter {
public:
    static int total;
    int value;

    void bump() {
        total = total + 1;
        value = value + 1;
    }

    int weightOf(Color color) {
        return color == Color::RED ? 1 : 0;
    }
};

// The definition of the static member, outside of the class.
int Counter::total = 0;

// A structure with an aggregate that has no name.
struct Shape {
    union {
        int asInt;
        float asFloat;
    };
    int named;
};
