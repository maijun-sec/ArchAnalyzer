from .parser import Parser
from .report import Builder, Runner


class Checker:

    def check(self, fp):
        results = Runner().run("check")
        built = Builder().build()
        message = Parser().parse(fp)
        return results.failed + built.attempted + message.get_content_type()
