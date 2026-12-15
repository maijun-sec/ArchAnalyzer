#include "../left/Left.hpp"
#include "../right/Right.hpp"

// The wiring of the left half: it calls the right one.

int Left::value(int argument) {
    Right right;
    counter = counter + 1;
    return right.amount(argument);
}
