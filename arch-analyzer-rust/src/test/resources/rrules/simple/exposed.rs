// Exposed hands out every attribute it has and has no behaviour.
//
// Twelve attributes and no member: noa = npa = 12 and nom = 0.
// The criterion of the rule of the exposed state is noa == npa and
// nom <= 2 and npa >= 3.

/// A type that hands out every attribute it has.
pub struct Exposed {
    /// The alpha attribute.
    pub alpha: i32,
    /// The beta attribute.
    pub beta: i32,
    /// The gamma attribute.
    pub gamma: i32,
    /// The delta attribute.
    pub delta: i32,
    /// The epsilon attribute.
    pub epsilon: i32,
    /// The zeta attribute.
    pub zeta: i32,
    /// The eta attribute.
    pub eta: i32,
    /// The theta attribute.
    pub theta: i32,
    /// The iota attribute.
    pub iota: i32,
    /// The kappa attribute.
    pub kappa: i32,
    /// The lumen attribute.
    pub lumen: i32,
    /// The mu attribute.
    pub mu: i32,
}
