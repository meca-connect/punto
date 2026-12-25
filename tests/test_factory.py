import unittest
from factory import sources
from model_watch import affected, defaults


class Maintenance(unittest.TestCase):
    def test_exact_affected_column(self):
        table = ("| Shutdown date | Affected model | Recommended replacement |\n"
                 "| --- | --- | --- |\n"
                 "| **Jan 1, 2030** | \x60old\x60, \x60old-mini\x60 | \x60new\x60 |\n")
        result = affected("## Upcoming deprecations\n" + table + "\n## Past deprecations\n" + table)
        self.assertEqual(result, {"old": "Jan 1, 2030", "old-mini": "Jan 1, 2030"})
        self.assertEqual(len(defaults()), 3)

    def test_unreadable_notice_is_not_a_pass(self):
        with self.assertRaises(ValueError):
            affected("## Upcoming deprecations\n## Past deprecations\n")

    def test_source_scope(self):
        paths = [p.as_posix() for p in sources()]
        self.assertIn("src/ModelPolicy.java", paths)
        self.assertIn("tests/device/DiagramSmoke.java", paths)
        self.assertEqual(len(paths), len(set(paths)))
        for p in paths:
            self.assertNotRegex(p, r"^(\.tools|build|dist)/|\.(pun|apk|p12|secret|jks|log)$")
