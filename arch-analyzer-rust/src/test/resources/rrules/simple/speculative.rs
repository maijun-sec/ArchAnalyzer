// The speculative type has members that nobody calls.
//
// Eight members and eight of them uncalled: nom = 8 and unused_members = 8.
// The criterion of the rule is nom >= 8 and unused_members >= 5.

/// A type that carries members that nobody calls.
pub struct Speculative;

impl Speculative {
    /// Returns one.
    pub fn member1(&self) -> i32 {
        1
    }

    /// Returns two.
    pub fn member2(&self) -> i32 {
        2
    }

    /// Returns three.
    pub fn member3(&self) -> i32 {
        3
    }

    /// Returns four.
    pub fn member4(&self) -> i32 {
        4
    }

    /// Returns five.
    pub fn member5(&self) -> i32 {
        5
    }

    /// Returns six.
    pub fn member6(&self) -> i32 {
        6
    }

    /// Returns seven.
    pub fn member7(&self) -> i32 {
        7
    }

    /// Returns eight.
    pub fn member8(&self) -> i32 {
        8
    }
}
