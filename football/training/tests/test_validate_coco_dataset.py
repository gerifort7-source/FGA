import json
import tempfile
import unittest
from pathlib import Path
from football_training_validator import load_split


class DatasetValidatorTests(unittest.TestCase):
    def make_split(self, root: Path, name: str, video_id: str) -> None:
        folder = root / name
        folder.mkdir(parents=True)
        (folder / "frame.jpg").write_bytes(b"fixture")
        payload = {
            "images": [{"id": 1, "file_name": "frame.jpg", "video_id": video_id}],
            "annotations": [{"id": 1, "image_id": 1, "category_id": 1,
                             "bbox": [1, 2, 10, 12], "area": 120, "iscrowd": 0}],
            "categories": [{"id": 1, "name": "ball"}],
        }
        (folder / "_annotations.coco.json").write_text(json.dumps(payload), encoding="utf-8")

    def test_valid_split_is_loaded(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.make_split(root, "train", "abcdefghijk")
            data, videos = load_split(root, "train")
            self.assertEqual(len(data["images"]), 1)
            self.assertEqual(videos, {"abcdefghijk"})

    def test_missing_image_is_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            folder = root / "train"
            folder.mkdir()
            payload = {"images": [{"id": 1, "file_name": "missing.jpg"}],
                       "annotations": [], "categories": []}
            (folder / "_annotations.coco.json").write_text(json.dumps(payload), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "does not exist"):
                load_split(root, "train")


if __name__ == "__main__":
    unittest.main()
