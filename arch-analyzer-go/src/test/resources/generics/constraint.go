package generics

// Named is anything that carries a name.
type Named interface {
	Name() string
}

// Box holds a value that has a name.
type Box[T Named] struct {
	Value T
}

// Label reads the name of the value in the box.
func (b Box[T]) Label() string {
	return b.Value.Name()
}

// Unbox takes the value out of a box.
func Unbox[T Named](b Box[T]) T {
	return b.Value
}
