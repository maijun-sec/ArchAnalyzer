#include "orders.hpp"
#include "../config/limits.hpp"

// A type of the shop reads the global state of the configuration: a
// dependency that no interface states.
int Order::check() const {
    return LIMIT;
}

// A local variable hides the global of the same name.
int Order::with_limit(int limit) const {
    int LIMIT = 3;
    return LIMIT + limit;
}

// A type reads the global state of its own package.
int Budget::remaining() const {
    return BUDGET;
}

// A free function reads the global state as well.
int total() {
    return LIMIT + BUDGET + RETRIES;
}
