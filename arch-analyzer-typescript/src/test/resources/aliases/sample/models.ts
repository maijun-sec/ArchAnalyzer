export class User {
  id: number;
  name: string;
}

export interface Shape {
  area(): number;
}

// The alias writes the type out, so it is the name of that type.
export type UserDto = {
  id: number;
  label: string;
};

// The alias stands for a type that is named elsewhere, so it is expanded.
export type UserRef = UserDto;

export type UserAlias = User;

// The alias names a union of types and a collection of types.
export type UserOrShape = User | Shape;

export type UserList = User[];
