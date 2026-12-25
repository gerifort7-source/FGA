#!/usr/bin/env python3
"""Fine-tune RF-DETR Nano on FC Mobile COCO data and optionally export LiteRT.

The exported artifact is not a drop-in replacement for the app's current two-graph
COCO-91 decoder until tensor metadata, class mapping and preprocessing are validated.
"""
from __future__ import annotations
import argparse, json
from pathlib import Path
from rfdetr import RFDETRNano

def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset", type=Path, required=True)
    parser.add_argument("--output", type=Path, default=Path("training-output"))
    parser.add_argument("--epochs", type=int, default=40)
    parser.add_argument("--batch-size", type=int, default=2)
    parser.add_argument("--learning-rate", type=float, default=1e-4)
    parser.add_argument("--export-litert", action="store_true")
    args = parser.parse_args()
    for split in ("train", "valid", "test"):
        annotation = args.dataset / split / "_annotations.coco.json"
        if not annotation.is_file():
            raise SystemExit(f"Missing COCO annotation file: {annotation}")
    if args.epochs < 1 or args.batch_size < 1 or args.learning_rate <= 0:
        parser.error("epochs, batch-size and learning-rate must be positive")
    args.output.mkdir(parents=True, exist_ok=True)
    model = RFDETRNano()
    model.train(dataset_dir=str(args.dataset), epochs=args.epochs,
                batch_size=args.batch_size, lr=args.learning_rate,
                output_dir=str(args.output / "rfdetr"))
    checkpoint = args.output / "rfdetr" / "checkpoint_best_total.pth"
    if not checkpoint.is_file():
        raise SystemExit("Training ended without checkpoint_best_total.pth; inspect logs.")
    report = {
        "status": "trained_detector_checkpoint_created",
        "checkpoint": str(checkpoint), "dataset": str(args.dataset),
        "epochs_requested": args.epochs, "batch_size": args.batch_size,
        "learning_rate": args.learning_rate, "export_requested": args.export_litert,
        "android_integration": "NOT_VALIDATED",
    }
    if args.export_litert:
        exported_model = RFDETRNano(pretrain_weights=str(checkpoint))
        exported_model.export(format="litert", output_name="fc-mobile-rfdetr-nano")
        report["litert_export"] = "export command completed; inspect .tflite and .rfdetr.json"
        report["android_integration"] = (
            "NOT_VALIDATED: current app expects split graphA/graphB tensors and COCO-91 outputs"
        )
    (args.output / "training-report.json").write_text(
        json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, indent=2))

if __name__ == "__main__":
    main()
