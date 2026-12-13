#pragma once
#include <cmath>

// A base class declared in a header.
class Shape {
public:
    virtual ~Shape() = default;
    virtual double area() const;
    const char* name() const { return name_; }
protected:
    const char* name_;
};

// A derived class, also declared in a header.
class Circle : public Shape {
public:
    explicit Circle(double radius);
    double area() const override;
private:
    double radius_;
};

// A plain struct used as a parameter.
struct Point {
    double x;
    double y;
};
