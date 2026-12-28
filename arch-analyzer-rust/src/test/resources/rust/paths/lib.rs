// The crate root of the sample.
//
// The three words that name the project itself - the crate, the module and
// the module above it - are paths inside the project, and the types they
// name are the ones the model holds. A use declaration binds a name to a
// type of another module, and the model follows the name there.

pub mod inner;

use crate::inner::Marked;

pub use crate::inner::Marked as Exported;

/// A point in the plane.
pub struct Point {
    /// The horizontal coordinate.
    pub x: i32,
}

/// Builds a point.
pub fn build() -> Point {
    Point { x: 0 }
}

/// Takes the point of the crate by the path of the crate.
pub fn crate_point(point: crate::Point) -> i32 {
    point.x
}

/// Takes the thing of the module by the path of the crate.
pub fn crate_module(thing: crate::inner::Marked) -> i32 {
    thing.value
}

/// Takes the thing of the crate by the name the crate hands it out under.
pub fn crate_export(thing: crate::Exported) -> i32 {
    thing.value
}

/// Takes the thing of the module by the name the import binds.
pub fn imported(thing: Marked) -> i32 {
    thing.value
}
