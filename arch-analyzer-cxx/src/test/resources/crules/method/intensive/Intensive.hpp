#pragma once

// The three types whose operations the method of the other file calls.
//
class First {
public:
    int one() const { return 1; }
    int two() const { return 2; }
    int three() const { return 3; }
    int four() const { return 4; }
};

class Second {
public:
    int one() const { return 1; }
    int two() const { return 2; }
    int three() const { return 3; }
    int four() const { return 4; }
};

class Third {
public:
    int one() const { return 1; }
    int two() const { return 2; }
    int three() const { return 3; }
    int four() const { return 4; }
};

// A type with three operations only: the method that calls them makes too
// few calls to be an intensive coupling.
class Sparse {
public:
    int one() const { return 1; }
    int two() const { return 2; }
    int three() const { return 3; }
};

// A method that calls the twelve operations of three types.
//
// external_calls = 12 and external_types = 3. The criterion of the rule is
// external_calls > 10 and external_types <= 3: the method calls a large
// number of the operations of other types, and those calls concentrate in
// three classes.

class Intensive {
public:
    int total(const First& first, const Second& second, const Third& third) {
        return first.one() + first.two() + first.three() + first.four()
             + second.one() + second.two() + second.three() + second.four()
             + third.one() + third.two() + third.three() + third.four();
    }

    // A method that calls three operations of one type: too few calls to be
    // an intensive coupling, even though they are of the same type.
    int sparse(const Sparse& sparse) {
        return sparse.one() + sparse.two() + sparse.three();
    }
};
