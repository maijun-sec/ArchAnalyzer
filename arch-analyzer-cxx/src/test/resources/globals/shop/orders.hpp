#pragma once

// The shop package: it holds its own global state and reads the global state
// of the configuration package.

int BUDGET = 100;

class Order {
public:
    int check() const;
    int with_limit(int limit) const;
};

class Budget {
public:
    int remaining() const;
};
