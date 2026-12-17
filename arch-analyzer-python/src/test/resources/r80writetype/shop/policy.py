class Policy:
    "A policy of the shop."


class DefaultPolicy(Policy):
    "The policy that the shop uses when it is given none."

    def __init__(self, strict=None):
        self.strict = strict or DefaultPolicy()

    def expired(self):
        return self._now


class Jar:
    "The jar that holds the cookies of the shop."

    def __init__(self, policy=None):
        self._policy = policy or DefaultPolicy()

    def refresh(self):
        self._policy._now = 5
