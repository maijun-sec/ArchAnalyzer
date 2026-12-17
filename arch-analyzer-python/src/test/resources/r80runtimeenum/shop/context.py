from enum import IntFlag

IntFlag._convert_('Options', __name__, lambda name: True)


class Context:
    "A context of the shop."

    def options(self):
        return Options.OP_NO_SSLv3
