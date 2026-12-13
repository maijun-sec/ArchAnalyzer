// A template sample: what the frontend records of a program that uses
// templates. The body of a template is not visible to libclang, so what is
// measured here is the shape of the program and not the work inside the
// templates.

// A template class with a field, a constructor and member functions.
template <typename T>
class Box {
public:
    explicit Box(T value) : value_(value) {}
    T get() const { return value_; }
    void set(T value) { value_ = value; }
    int size() const { return 1; }
private:
    T value_;
};

// A template function at file scope.
template <typename T>
T twice(T value) {
    return value + value;
}

// A member template.
class Holder {
public:
    template <typename T>
    T echo(T value) { return value; }
};

// An explicit specialization of a function template.
template <>
int twice<int>(int value) {
    return value;
}

// An explicit specialization of a class template.
template <>
class Box<bool> {
public:
    bool get() const { return true; }
};

// A variadic template.
template <typename... Args>
int count(Args... args) { return sizeof...(args); }

// A template with a non-type parameter.
template <int N>
struct Fixed {
    int value;
};

// A plain type, used as the argument of a template.
struct Point {
    int x;
    int y;
};

// A use of a template: the instantiation names the template.
Point makePoint() {
    Point point;
    point.x = 1;
    point.y = 2;
    return point;
}

// A use of a specialization: the instantiation names the specialization.
bool flag() {
    Box<bool> box;
    return box.get();
}

// A call of a template function.
int twiceAPoint() {
    return twice<int>(3);
}
