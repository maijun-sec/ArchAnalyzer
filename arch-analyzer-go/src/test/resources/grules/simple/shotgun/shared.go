package shotgun

// Shared is read all over the place.
//
// Three attributes, and two of them are read by three other types:
// noa = 3 and shared_attributes = 2. The criterion of the rule is
// shared_attributes >= 2 and noa >= 3.
type Shared struct {
	First  int
	Second int
	Third  int
}
