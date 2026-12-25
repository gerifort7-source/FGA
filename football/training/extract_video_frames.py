#!/usr/bin/env python3
"""Extract reproducible frames from locally available, authorized FC Mobile videos.

This script does not download YouTube videos. Supply local video files obtained through
an authorized route and the matching public source URL for provenance.
"""
from __future__ import annotations
import argparse, csv, hashlib, json, re
from pathlib import Path
from urllib.parse import urlparse
import cv2

OFFICIAL_SOURCES = {
    "0SpKwOPGxX0": {
        "title": "FC Mobile Tips and Tricks - How to pass and create chances",
        "url": "https://www.youtube.com/watch?v=0SpKwOPGxX0",
        "publisher": "EA Help",
    },
    "axf1DO84QUk": {
        "title": "FC Mobile Tips and Tricks - How to optimize your settings for better control",
        "url": "https://www.youtube.com/watch?v=axf1DO84QUk",
        "publisher": "EA Help",
    },
}

def youtube_id(url: str) -> str:
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower()
    if host not in {"youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be", "www.youtu.be"}:
        raise ValueError(f"Only YouTube source URLs are accepted: {url}")
    if host.endswith("youtu.be"):
        candidate = parsed.path.strip("/").split("/")[0]
    else:
        candidate = next((v for k, v in
                          (part.split("=", 1) for part in parsed.query.split("&") if "=" in part)
                          if k == "v"), "")
    if not re.fullmatch(r"[A-Za-z0-9_-]{11}", candidate):
        raise ValueError(f"Could not parse a valid YouTube video ID from {url}")
    return candidate

def digest_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()

def extract(video: Path, source_url: str, output: Path, interval: float) -> list[dict]:
    video_id = youtube_id(source_url)
    if not video.is_file():
        raise FileNotFoundError(video)
    capture = cv2.VideoCapture(str(video))
    if not capture.isOpened():
        raise RuntimeError(f"OpenCV could not open {video}")
    fps = capture.get(cv2.CAP_PROP_FPS)
    frame_count = int(capture.get(cv2.CAP_PROP_FRAME_COUNT))
    if fps <= 0 or frame_count <= 0:
        capture.release()
        raise RuntimeError(f"Invalid video metadata for {video}")
    duration = frame_count / fps
    step = max(1, round(interval * fps))
    source = OFFICIAL_SOURCES.get(video_id, {
        "title": video.stem, "url": source_url,
        "publisher": "Unverified YouTube source - review before training",
    })
    if source["url"] != source_url:
        raise ValueError("The URL does not match the canonical official-source URL")
    frame_dir = output / "staging" / video_id / "images"
    frame_dir.mkdir(parents=True, exist_ok=True)
    records, frame_index = [], 0
    source_hash = digest_file(video)
    while True:
        ok, frame = capture.read()
        if not ok:
            break
        if frame_index % step == 0:
            timestamp = frame_index / fps
            filename = f"{video_id}_{frame_index:09d}_{timestamp:010.3f}.jpg"
            destination = frame_dir / filename
            if not cv2.imwrite(str(destination), frame, [cv2.IMWRITE_JPEG_QUALITY, 95]):
                capture.release()
                raise RuntimeError(f"Could not write {destination}")
            records.append({
                "video_id": video_id, "source_url": source_url,
                "publisher": source["publisher"], "title": source["title"],
                "source_video_sha256": source_hash, "frame_index": frame_index,
                "timestamp_seconds": round(timestamp, 3), "fps": round(fps, 4),
                "duration_seconds": round(duration, 3),
                "width": int(frame.shape[1]), "height": int(frame.shape[0]),
                "image": str(destination.relative_to(output)).replace("\\\\", "/"),
                "annotation_status": "unlabelled",
            })
        frame_index += 1
    capture.release()
    return records

def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--video", action="append", required=True, type=Path)
    parser.add_argument("--source-url", action="append", required=True)
    parser.add_argument("--output", type=Path, default=Path("dataset"))
    parser.add_argument("--interval", type=float, default=0.5)
    args = parser.parse_args()
    if len(args.video) != len(args.source_url):
        parser.error("Pass one --source-url for every --video")
    if args.interval <= 0:
        parser.error("--interval must be positive")
    all_records = []
    for video, source_url in zip(args.video, args.source_url):
        records = extract(video, source_url, args.output, args.interval)
        all_records.extend(records)
        print(f"{video}: extracted {len(records)} frames")
    manifest = args.output / "staging" / "frames.csv"
    manifest.parent.mkdir(parents=True, exist_ok=True)
    with manifest.open("w", newline="", encoding="utf-8") as stream:
        if all_records:
            writer = csv.DictWriter(stream, fieldnames=list(all_records[0].keys()))
            writer.writeheader()
            writer.writerows(all_records)
    metadata = args.output / "staging" / "sources.json"
    metadata.write_text(json.dumps({
        "schema_version": 1, "frames": len(all_records),
        "sources": sorted({r["video_id"] for r in all_records}),
        "notice": "Staging only; annotate and split by source video before training.",
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Manifest: {manifest}")

if __name__ == "__main__":
    main()
