package driver

// The driver registers itself with the configuration of the project. The
// import binds no name, so the import itself is the only trace of the
// dependency: no type of the configuration is named anywhere.
import _ "example.com/project/config"

// Driver is the driver of the shop.
type Driver struct {
	Name string
}
