namespace cross {

// The C++ side of the pair of samples that the cross language test compares.
//
// The class carries the same members, the same statements and the same
// control structures as its Java counterpart, so that every measure that does
// not depend on the conventions of a language has to come out equal.
//
// The sample is given a collaborator, calls into it and reads its state.
// That is the coupling the two languages have to count the same way.
//
// The collaborator stands in the file of the sample, so that both sides of
// the pair hold the same two types in one file. It stands before the sample,
// because C++ needs a type to be complete before a member of it takes it by
// value.
class Helper {
public:
    int total;

    int add(int amount) {
        total = total + amount;
        return total;
    }
};

class Sample {
public:
    int run(Helper helper, int first, int second, int third) {
        int result = 0;
        if (first > 0) {
            if (second > 0) {
                result = first + second;
            } else {
                result = first - second;
            }
        } else {
            result = 0;
        }
        result = result + counter_;
        result = result + helper.add(third);
        result = result + helper.total;
        return result;
    }

    void step() {
        counter_ = counter_ + 1;
    }

private:
    int counter_;
    int other_;
};

}
