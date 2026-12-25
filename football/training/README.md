# FC Mobile video training pipeline

This directory contains a reproducible pipeline for building a game-specific vision dataset
and fine-tuning RF-DETR Nano. It does **not** claim that a trained policy or Android-compatible
model already exists.

## Official EA Help source videos

| Video | Teaches | Dataset use |
|---|---|---|
| [How to pass and create chances](https://www.youtube.com/watch?v=0SpKwOPGxX0) | Pass aim/power, ground/through/lob passes, gesture controls | Control semantics and selected supervised frames |
| [How to optimize settings for better control](https://www.youtube.com/watch?v=axf1DO84QUk) | Floating/static stick, button spacing, Auto Play and settings | HUD/control-layout classes and settings state |

These are teaching references, not synchronized expert-match demonstrations. They do not
provide exact action labels, full player identity, trajectories or outcomes for every frame.
Human review and annotation are required.

### Video rights and provenance

The extractor does not download YouTube videos. Supply local video files only when obtained
through an authorized method. Keep the public source URL, publisher, video ID and SHA-256 in
the manifest. Do not commit copyrighted videos or extracted frames to this repository.

## 1. Extract frames

Python 3.11+ with OpenCV:

~~~bash
python -m venv .venv
source .venv/bin/activate
pip install opencv-python
python football/training/extract_video_frames.py \
  --video /path/to/authorized-passing-tutorial.mp4 \
  --source-url https://www.youtube.com/watch?v=0SpKwOPGxX0 \
  --video /path/to/authorized-settings-tutorial.mp4 \
  --source-url https://www.youtube.com/watch?v=axf1DO84QUk \
  --interval 0.5 --output /path/to/fc-mobile-dataset
~~~

Frames and a CSV provenance manifest are written to staging. These are unlabelled examples.

## 2. Annotate objects

Use an annotation tool that exports COCO detection JSON. Initial visual classes:

- ball
- player
- selected_player
- teammate
- opponent
- goalkeeper
- referee

Annotate visible instances with tight boxes. Use selected_player only when the selection
indicator is actually visible; do not infer team identity from shirt color alone. Skip
ambiguous objects rather than inventing labels.

Create this structure:

~~~text
dataset/
  train/_annotations.coco.json + images
  valid/_annotations.coco.json + images
  test/_annotations.coco.json + images
~~~

Split by complete source video or match session, never randomly by adjacent frames.
Include video_id on every COCO image record; the validator rejects cross-split leakage.

## 3. Label actions separately

Object boxes alone cannot teach the agent which button to press. Create a JSONL action timeline
using action-label.schema.json, with one record per labelled action/event. Annotate the state
before the action, the action interval, movement vector (if any), and visible outcome.
UNKNOWN is preferable to a guessed action. Keep action labels separate from object detection
labels so perception and tactical policy can be evaluated independently.

The two EA Help videos are useful for control semantics, but not enough to train a robust H2H
policy. Continuous practice-match segments are needed showing both teams, ball, selected player,
HUD controls, actual action and result.

## 4. Validate and fine-tune

Install upstream RF-DETR training and LiteRT extras:

~~~bash
pip install "rfdetr[train,litert]"
python football/training/validate_coco_dataset.py --dataset /path/to/dataset
python football/training/train_rfdetr.py \
  --dataset /path/to/dataset --output /path/to/training-output \
  --epochs 40 --batch-size 2 --export-litert
~~~

RF-DETR training needs substantial compute. OnePlus Nord 4 is the intended inference device,
not the recommended training host. Use a free GPU notebook/runtime when available; free GPU
quotas are not guaranteed. No paid API or inference service is required. GitHub Actions should
validate code/data schemas, not pretend to train on an empty repository.

## 5. Android integration gate — mandatory

The current Android adapter (RfDetrNanoLiteRt.kt) is a two-graph LiteRT implementation
hard-wired to pretrained COCO-91 tensors (NUM_CLASSES=91, class IDs 1 and 37). A normal
RF-DETR LiteRT export is a separate artifact and is **not** a drop-in replacement.

Before shipping a fine-tuned model in the APK:

1. Record exported .rfdetr.json metadata and SHA-256.
2. Implement a metadata-driven LiteRT adapter, or prove graph split and tensor shapes match.
3. Map model class IDs to FC Mobile semantic classes; never assume COCO IDs.
4. Compare PyTorch and LiteRT predictions on a held-out test set.
5. Measure ball and selected-player recall, false positives and latency.
6. Run on OnePlus Nord 4 / Android 16 at actual game resolution.
7. Keep current detector as fallback until the new model passes.

## 6. What this pipeline does not train yet

The detector learns visual object classes, not tactical actions. The action timeline is the
data foundation for a later behavior-cloning policy. That policy must consume temporal
observations, predict a bounded action space, and be evaluated on held-out matches before it
can dispatch gestures.

## Licensing

RF-DETR package and Nano model family are documented upstream as Apache-2.0. That does not
grant rights to redistribute EA video, game assets or extracted frames. Keep media and datasets
out of the public Git repository unless distribution rights are clear.
