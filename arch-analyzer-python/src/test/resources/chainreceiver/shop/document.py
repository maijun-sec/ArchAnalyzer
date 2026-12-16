from .paragraph import Paragraph


class Document:
    def add_picture(self, path: str) -> int:
        run = self.add_paragraph().add_run()
        return run.add_picture(path)

    def add_paragraph(self) -> Paragraph:
        return Paragraph()
