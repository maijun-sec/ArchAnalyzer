class Request:
    def register_hook(self, name, fn):
        return 1


class Auth:
    def __call__(self, request) -> Request:
        return Request()
