import { User, Shape, UserDto, UserRef, UserAlias, UserOrShape, UserList } from './models';

export class Service {
  user: User;
  shape: Shape;
  dto: UserDto;
  ref: UserRef;
  alias: UserAlias;
  union: UserOrShape;
  list: UserList;

  build(dto: UserDto): UserDto {
    return dto;
  }
}
