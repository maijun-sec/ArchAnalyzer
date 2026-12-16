class Provider:
    def has_metadata(self, name):
        return True


class Distribution:
    def __getattr__(self, name):
        return getattr(self._provider, name)


def check(distribution: Distribution):
    distribution.has_metadata("PKG-INFO")
