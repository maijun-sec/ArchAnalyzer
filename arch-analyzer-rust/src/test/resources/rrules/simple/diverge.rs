// The target is what five clients ask for different things.
//
// Eight members and five clients: nom = 8 and client_classes = 5. The
// criterion of the rule is nom >= 8 and client_classes >= 5.
//
// Every client asks for a different thing, so three of the eight members
// are called by nobody: unused_members = 3 and the criterion of the
// speculative generality, unused_members >= 5, does not hold.

/// The type that five clients ask for different things.
pub struct Target;

impl Target {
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

/// Client number 1 asks the target for one thing.
pub struct Client1;

impl Client1 {
    /// Asks for one thing.
    pub fn ask(&self, target: &Target) -> i32 {
        target.member1()
    }
}

/// Client number 2 asks the target for one thing.
pub struct Client2;

impl Client2 {
    /// Asks for one thing.
    pub fn ask(&self, target: &Target) -> i32 {
        target.member2()
    }
}

/// Client number 3 asks the target for one thing.
pub struct Client3;

impl Client3 {
    /// Asks for one thing.
    pub fn ask(&self, target: &Target) -> i32 {
        target.member3()
    }
}

/// Client number 4 asks the target for one thing.
pub struct Client4;

impl Client4 {
    /// Asks for one thing.
    pub fn ask(&self, target: &Target) -> i32 {
        target.member4()
    }
}

/// Client number 5 asks the target for one thing.
pub struct Client5;

impl Client5 {
    /// Asks for one thing.
    pub fn ask(&self, target: &Target) -> i32 {
        target.member5()
    }
}
