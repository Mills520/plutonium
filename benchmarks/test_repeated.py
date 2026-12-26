from pathlib import Path
from tempfile import TemporaryDirectory
from unittest import TestCase

from repeated import repeated


class RepeatedTest(TestCase):
    def setUp(self):
        folder = TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.files = []
        for i, frames in enumerate((1200, 1320, 1200, 1180)):
            root = Path(folder.name) / str(i)
            root.mkdir()
            (root / "client.log").write_text("PPSTABLE 0\n")
            mode = "defaults" if i % 2 else "fabric"
            if mode == "defaults":
                (root / "plutonium-test.jar").write_bytes(b"build")
            path = root / "results.txt"
            path.write_text("".join(
                f"{trial} {scene} {mode} {frames} 1600 elapsedNs=6000000000 p95us=1100 p999us=2500 "
                "slow1ns=2200000 slow01ns=3300000 fpsLimit=260 resolution=1920x1080 distance=12 seed=1\n"
                for trial in range(4) for scene in ("vista", "trail", "turn")))
            self.files.append(path)

    def test_pooled_gain_does_not_mask_pair_regression(self):
        row = next(repeated(self.files))
        self.assertGreater(row[4], 0)
        self.assertLess(row[5], 0)
        self.assertFalse(row[7])

    def test_distinct_launches_required(self):
        with self.assertRaises(ValueError):
            list(repeated(self.files[:2] * 2))

    def test_changed_jar_rejected(self):
        self.files[-1].with_name("plutonium-test.jar").write_bytes(b"other")
        with self.assertRaises(ValueError):
            list(repeated(self.files))

    def test_instrumented_run_rejected(self):
        self.files[-1].with_name("client.log").write_text("PPCYCLE 1\nPPSTABLE 1\n")
        with self.assertRaises(ValueError):
            list(repeated(self.files))
