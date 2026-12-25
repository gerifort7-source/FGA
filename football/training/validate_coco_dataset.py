#!/usr/bin/env python3
"""Validate COCO splits and prevent source-video leakage between train/valid/test."""
from __future__ import annotations
import argparse, json
from pathlib import Path

REQUIRED_SPLITS = ("train", "valid", "test")

def load_split(root: Path, split: str):
    folder = root / split
    annotation_file = folder / "_annotations.coco.json"
    if not annotation_file.is_file():
        raise ValueError(f"{split}: missing {annotation_file}")
    data = json.loads(annotation_file.read_text(encoding="utf-8"))
    for key in ("images", "annotations", "categories"):
        if not isinstance(data.get(key), list):
            raise ValueError(f"{split}: '{key}' must be an array")
    image_ids, source_videos = set(), set()
    for image in data["images"]:
        image_id, filename = image.get("id"), image.get("file_name")
        if image_id is None or not isinstance(filename, str):
            raise ValueError(f"{split}: each image needs id and file_name")
        if image_id in image_ids:
            raise ValueError(f"{split}: duplicate image id {image_id}")
        image_ids.add(image_id)
        if not (folder / filename).is_file():
            raise ValueError(f"{split}: image file does not exist: {folder / filename}")
        if image.get("video_id"):
            source_videos.add(str(image["video_id"]))
    category_ids = {c.get("id") for c in data["categories"]}
    for annotation in data["annotations"]:
        if annotation.get("image_id") not in image_ids:
            raise ValueError(f"{split}: annotation references unknown image_id")
        bbox = annotation.get("bbox")
        if not isinstance(bbox, list) or len(bbox) != 4:
            raise ValueError(f"{split}: bbox must be [x,y,width,height]")
        if annotation.get("category_id") not in category_ids:
            raise ValueError(f"{split}: unknown category_id")
        if any(not isinstance(v, (int, float)) for v in bbox) or bbox[2] <= 0 or bbox[3] <= 0:
            raise ValueError(f"{split}: bbox coordinates must be numeric and width/height positive")
    return data, source_videos

def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset", type=Path, required=True)
    args = parser.parse_args()
    splits = {name: load_split(args.dataset, name) for name in REQUIRED_SPLITS}
    category_sets = {
        name: {(item["id"], item["name"]) for item in data["categories"]}
        for name, (data, _) in splits.items()
    }
    if len({frozenset(value) for value in category_sets.values()}) != 1:
        raise ValueError("train/valid/test must use exactly the same category IDs and names")
    video_owners = {}
    for split, (_, video_ids) in splits.items():
        for video_id in video_ids:
            previous = video_owners.setdefault(video_id, split)
            if previous != split:
                raise ValueError(f"Source video {video_id} leaks across {previous} and {split}")
    summary = {split: {"images": len(data["images"]),
                       "annotations": len(data["annotations"]),
                       "source_videos": sorted(video_ids)}
               for split, (data, video_ids) in splits.items()}
    print(json.dumps({"valid": True, "splits": summary}, ensure_ascii=False, indent=2))

if __name__ == "__main__":
    main()
