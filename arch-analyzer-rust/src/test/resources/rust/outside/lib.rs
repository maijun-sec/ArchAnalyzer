// The types that the project declares.
pub struct Point {
    pub x: i32,
    pub y: i32,
}

// A generic function: the type parameter is declared by the function
// itself, and a name of it stands for no type of the project.
pub fn identity<T>(value: T) -> T {
    value
}

// A type of the standard library that the file brings in.
use std::collections::HashMap;

pub fn counts() -> HashMap<String, u32> {
    HashMap::new()
}

// A type of the standard library that is written with its module.
pub fn render(value: &std::fmt::Formatter) -> std::fmt::Result {
    write!(value, "point")
}

// A type of the project, and a type parameter of an implementation.
pub fn move_to(point: Point, delta: i32) -> Point {
    Point { x: point.x + delta, y: point.y }
}
