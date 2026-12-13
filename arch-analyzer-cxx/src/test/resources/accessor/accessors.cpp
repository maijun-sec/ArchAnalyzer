// A small C++ translation unit that carries the shapes of an accessor.
//
// It deliberately has no #include, so that it parses without a C++ standard
// library being installed on the machine that runs the tests.

namespace demo {

// The state of a ledger, which another type reaches into.
struct Ledger {
    int amount;
};

// A class with a getter, a setter and a method that carries behaviour.
class Account {
public:
    explicit Account(int balance);

    // The accessors: they hand out the state of the class and nothing else.
    int getBalance() const;
    void setBalance(int balance);
    bool isEmpty() const;

    // A member that hands out its field under the name of that field.
    int balance() const;

    // A method that carries behaviour.
    int withdraw(int amount);

    // A method that reaches into the state of another type.
    int borrowed(const Ledger& ledger) const;

private:
    int balance_;
    int other_;
};

// A class that only carries data: a data class.
class Point {
public:
    int getX() const { return x_; }
    void setX(int x) { x_ = x; }
    int getY() const { return y_; }
    void setY(int y) { y_ = y; }
    int getZ() const { return z_; }
    void setZ(int z) { z_ = z; }
private:
    int x_;
    int y_;
    int z_;
};

Account::Account(int balance) : balance_(balance), other_(0) {}

int Account::getBalance() const {
    return balance_;
}

void Account::setBalance(int balance) {
    balance_ = balance;
}

bool Account::isEmpty() const {
    return balance_ == 0;
}

int Account::balance() const {
    return balance_;
}

int Account::withdraw(int amount) {
    if (amount > balance_) {
        return 0;
    }
    balance_ = balance_ - amount;
    return amount;
}

int Account::borrowed(const Ledger& ledger) const {
    return ledger.amount;
}

}  // namespace demo
