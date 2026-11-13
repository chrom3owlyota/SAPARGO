import hashlib
import importlib.util
import io
import tarfile
import tempfile
import unittest
import zipfile
from pathlib import Path

spec = importlib.util.spec_from_file_location("read_release", Path(__file__).parents[1] / "read-release.py")
release = importlib.util.module_from_spec(spec)
spec.loader.exec_module(release)


class ReleaseArchiveTest(unittest.TestCase):
    def bundle(self, root, *, bad_hash=False, extra=None, symlink=False, frontend=True):
        jar = io.BytesIO()
        with zipfile.ZipFile(jar, "w") as archive:
            archive.writestr("BOOT-INF/classes/kg/attractor/sapargo/SapargoApplication.class", b"test")
            if frontend:
                archive.writestr("BOOT-INF/classes/static/index.html", "<html></html>")
        data = jar.getvalue()
        checksum = ("0" * 64 if bad_hash else hashlib.sha256(data).hexdigest()) + "  app.jar\n"
        target = Path(root) / "release.tar"
        with tarfile.open(target, "w") as archive:
            for name, content in [("app.jar", data), ("app.jar.sha256", checksum.encode())]:
                member = tarfile.TarInfo(name)
                member.size = len(content)
                if symlink and name == "app.jar":
                    member.type = tarfile.SYMTYPE
                    member.linkname = "/etc/passwd"
                    member.size = 0
                archive.addfile(member, io.BytesIO(content))
            if extra:
                archive.addfile(tarfile.TarInfo(extra), io.BytesIO())
        return target, hashlib.sha256(data).hexdigest()

    def test_valid_jar_is_verified_and_extracted(self):
        with tempfile.TemporaryDirectory() as root:
            bundle, checksum = self.bundle(root)
            self.assertEqual(checksum, release.unpack(bundle, root))
            self.assertTrue((Path(root) / "app.jar").is_file())

    def test_modified_jar_is_rejected(self):
        with tempfile.TemporaryDirectory() as root:
            bundle, _ = self.bundle(root, bad_hash=True)
            with self.assertRaisesRegex(ValueError, "checksum does not match"):
                release.unpack(bundle, root)

    def test_paths_links_and_duplicate_members_are_rejected(self):
        for options in ({"extra": "../outside"}, {"extra": "app.jar"}, {"symlink": True}):
            with self.subTest(options=options), tempfile.TemporaryDirectory() as root:
                bundle, _ = self.bundle(root, **options)
                with self.assertRaises(ValueError):
                    release.unpack(bundle, root)
                self.assertFalse((Path(root) / "app.jar").exists())

    def test_jar_without_frontend_is_rejected(self):
        with tempfile.TemporaryDirectory() as root:
            bundle, _ = self.bundle(root, frontend=False)
            with self.assertRaisesRegex(ValueError, "does not include the frontend"):
                release.unpack(bundle, root)


if __name__ == "__main__":
    unittest.main()
