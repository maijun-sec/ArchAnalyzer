use crate::center::Center;
use crate::center::CenterContract;

/// The first of the five packages that use the schizophrenic module.
///
/// The package depends on one package and no package depends on it, so its
/// instability is one: the criterion of the stable abstraction principle does not
/// hold.
///
/// The member calls two members of the module, so it is no pure delegation
/// and the criterion of the middle man does not hold.

pub struct CallerOne {
}

impl CallerOne {
    /// The member that uses the module.
    pub fn invoke(&self, center: &Center, contract: &CenterContract) -> i32 {
        contract.contract() + center.count()
    }
}
