from .auth import Auth


def make():
    request = Auth()(None)
    request.register_hook("response", None)
