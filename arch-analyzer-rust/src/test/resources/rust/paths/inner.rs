// The module of the sample.
//
// It holds a type that the crate root reaches by the path of the crate.

/// A thing that carries a number.
pub struct Marked {
    /// The number it carries.
    pub value: i32,
}

/// Takes the point of the crate by the name of the module above it.
pub fn parent_point(point: super::Point) -> i32 {
    point.x
}

/// Takes its own type by the name of its own module.
pub fn own(thing: self::Marked) -> i32 {
    thing.value
}
