package generics

// Stack is a container that keeps values of one type.
type Stack[T any] struct {
	items []T
}

// Push puts a value on the stack.
func (s *Stack[T]) Push(v T) {
	s.items = append(s.items, v)
}

// Pop takes the top value off the stack.
func (s *Stack[T]) Pop() (T, bool) {
	var zero T
	if len(s.items) == 0 {
		return zero, false
	}
	top := s.items[len(s.items)-1]
	s.items = s.items[:len(s.items)-1]
	return top, true
}

// Size tells how many values are on the stack.
func (s *Stack[T]) Size() int {
	return len(s.items)
}

// Map turns every value of a slice into a value of another type.
func Map[T any, U any](values []T, f func(T) U) []U {
	out := make([]U, 0, len(values))
	for _, v := range values {
		out = append(out, f(v))
	}
	return out
}

// Pair keeps a key with a value.
type Pair[K comparable, V any] struct {
	Key   K
	Value V
}

// KeyOf reads the key of a pair.
func KeyOf[K comparable, V any](p Pair[K, V]) K {
	return p.Key
}

// NewStack builds an empty stack.
func NewStack[T any]() *Stack[T] {
	return &Stack[T]{items: make([]T, 0)}
}

// UseGenerics exercises the generic types and functions of this file.
func UseGenerics() int {
	s := NewStack[int]()
	s.Push(1)
	s.Push(2)
	top, ok := s.Pop()
	_ = top
	if !ok {
		return 0
	}
	p := Pair[string, int]{Key: "a", Value: 1}
	key := KeyOf(p)
	return len(key)
}
