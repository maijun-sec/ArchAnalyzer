import { User } from './user';

/**
 * The service that keeps the users of the system.
 */
export class UserService {
    users: User[];

    constructor() {
        this.users = [];
    }

    register(user: User): string {
        this.users.push(user);
        return user.id;
    }
}
