package exports

// Exported is a type that the other packages may use.
type Exported struct {
	// Value is the state of the type.
	Value int
}

// hidden is a type that the other packages may not use.
type hidden struct {
	value int
}

// named is a type of an integer: it is not a structure and not an interface.
type named int
