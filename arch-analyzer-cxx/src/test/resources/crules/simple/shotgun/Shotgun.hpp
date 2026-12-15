#pragma once

// A type whose attributes are read all over the place.
//
//
// Three attributes, and two of them are read by three other types: noa =
// 3 and shared_attributes = 2. The criterion of the rule is
// shared_attributes >= 2 and noa >= 3.

class Shared {
public:
    int first;
    int second;
    int third;
};

class Reader1 {
public:
    int read(const Shared& shared) {
        return shared.first + shared.second;
    }
};

class Reader2 {
public:
    int read(const Shared& shared) {
        return shared.first + shared.second;
    }
};

class Reader3 {
public:
    int read(const Shared& shared) {
        return shared.first + shared.second;
    }
};
