#include "../left/Left.hpp"
#include "../right/Right.hpp"

// The wiring of the right half: it calls the left one.

int Right::value(int argument) {
    Left left;
    counter = counter + 1;
    return left.amount(argument);
}
