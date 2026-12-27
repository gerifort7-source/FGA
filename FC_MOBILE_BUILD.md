# FC Mobile Assistant build and first-run diagnostics

The default-branch `.github/workflows/pr-build.yml` now builds both the CI package and
standalone FC Mobile Assistant package. It downloads and SHA-256 verifies the pinned
local RF-DETR Nano LiteRT assets, runs unit tests, assembles both variants, and uploads
the standalone FC Mobile APK as an Actions artifact.

## First-run checks

1. Enable the Assistant Accessibility service.
2. Start screen capture and grant the Android MediaProjection permission.
3. Wait until the first non-empty screenshot frame has been received and the local
   RF-DETR runtime and control loop are ready.
4. Launch FC Mobile from the Assistant.
5. Use the persistent notification action **Тест стика** while the game is in the
   foreground to send one isolated rightward joystick drag.

A completed Android Accessibility gesture callback confirms that Android completed
the gesture dispatch. It does **not** prove that FC Mobile moved the controlled player.
If the player does not move, calibrate the joystick anchor and radius against the
actual in-game HUD before enabling autonomous play.

The generic RF-DETR Nano COCO detector is not a trained FC Mobile tactical policy.
The current tactical decisions are rule-based and must not be described as a trained
or fully autonomous gameplay model.
