# FC Mobile calibration profile (version 1)

The FC Mobile runtime requires an imported profile. HUD locations, player kits, camera zoom and display scaling vary; fixed action-button coordinates are not safe.

Import a ZIP from the FC Mobile Assistant home screen. The ZIP must contain `profile.json` at its root and PNG templates for each referenced image. The installer rejects path traversal, more than 100 files, or more than 60 MiB of expanded data.

## OnePlus Nord 4 settings

Set FC Mobile → Settings → Gameplay as follows:

- Floating Virtual Stick: ON.
- Game Controls: OFF (virtual joystick remains on the LEFT).
- Auto Play: OFF.
- Auto-Pass and Shoot: OFF.

The floating virtual stick appears at the first touch point in the left movement zone. The assistant begins a touch at the profile anchor, moves the same finger toward the direction selected by its decision engine, and keeps the touch down for the configured duration.

## Required captures

Capture from the actual game on the target phone, in landscape, using the same button layout used during matches. The runtime normalizes compatible frames to the 2048×916 reference size before matching; frames with an aspect ratio more than 4% from the reference are rejected to prevent coordinate drift.

- Controls in the supplied screenshots: PASS, THROUGH, CLEAR and SPRINT. The screenshot does not show a dedicated SHOOT button, so this profile does not include one. The runtime requires a separate SHOOT_BUTTON template before it can perform shots; it will never relabel CLEAR as SHOOT.
- Objects: ball, controlled player, teammate and opponent. Player crops should include enough jersey/outline detail to distinguish teams; use multiple templates for camera and zoom variations.
- Signals are optional. The current profile contains a corner-camera selector marker. Free kick, penalty, throw-in, goal-kick, pause and result markers must be captured separately before those states can be distinguished reliably.
- Pitch bounds: normalized playable-field rectangle in the screenshot (0.0–1.0).
- Attack direction: the direction your team attacks in the calibrated half.

## JSON schema

```json
{
  "version": 1,
  "mode": "HEAD_TO_HEAD",
  "attackDirection": "LEFT_TO_RIGHT",
  "pitch": {
    "left": 0.06,
    "top": 0.08,
    "right": 0.94,
    "bottom": 0.92
  },
  "penaltyArea": {
    "left": 0.76,
    "top": 0.28,
    "right": 0.94,
    "bottom": 0.72
  },
  "preferredGoalZone": {
    "left": 0.84,
    "top": 0.38,
    "right": 0.94,
    "bottom": 0.62
  },
  "virtualJoystick": {
    "mode": "FLOATING",
    "anchorX": 0.15,
    "anchorY": 0.76,
    "radiusX": 0.04,
    "radiusY": 0.08,
    "moveDurationMs": 600
  },
  "controls": [
    {
      "target": "PASS_BUTTON",
      "image": "controls/pass.png",
      "arrows": {
        "UP": "arrows/pass_up.png",
        "LEFT": "arrows/pass_left.png"
      }
    },
    {
      "target": "THROUGH_BALL_BUTTON",
      "image": "controls/through.png"
    },
    {
      "target": "CLEAR_BALL_BUTTON",
      "image": "controls/clear.png",
      "threshold": 0.72
    },
    {
      "target": "SPRINT_BUTTON",
      "image": "controls/sprint.png"
    }
  ],
  "objects": [
    {
      "kind": "BALL",
      "image": "objects/ball.png",
      "threshold": 0.86
    },
    {
      "kind": "CONTROLLED_PLAYER",
      "image": "objects/controlled.png",
      "threshold": 0.86
    },
    {
      "kind": "TEAMMATE",
      "image": "objects/teammate.png",
      "threshold": 0.86
    },
    {
      "kind": "OPPONENT",
      "image": "objects/opponent.png",
      "threshold": 0.86
    }
  ],
  "signals": [
    {
      "kind": "CORNER_KICK_OVERLAY",
      "image": "signals/corner.png",
      "threshold": 0.84
    }
  ]
}
```

All paths are relative to the ZIP root. Enums are case-sensitive. `mode` is one of `HEAD_TO_HEAD`, `VS_ATTACK`, `MANAGER`; `attackDirection` is one of `LEFT_TO_RIGHT`, `RIGHT_TO_LEFT`, `TOP_TO_BOTTOM`, `BOTTOM_TO_TOP`. All bounds must be normalized and have left < right, top < bottom. The penaltyArea is required for automatic corner-target selection; preferredGoalZone is optional.

`virtualJoystick.mode` is currently `FLOATING` for the supplied profile. `anchorX` and `anchorY` define where the first touch is created. `radiusX` and `radiusY` define the directional drag range. `moveDurationMs` controls how long the finger remains down while moving. For `FIXED` mode, a separate `VIRTUAL_JOYSTICK` image template must be included in `controls`; fixed-stick calibration is not supplied for this device yet.

The `CLEAR_BALL_BUTTON` entry represents only the visible clearance control. A separate `SHOOT_BUTTON` entry may be added when a screenshot captures that control; it is optional during profile import, but shooting decisions safely become NO_OP until the template is present.

## Current limitations

This profile format is a calibration interface, not a pre-trained model. Template matching can fail when sprites animate, overlap, rotate or change scale. The generic COCO detector can also miss FC Mobile's stylized graphics. Do not lower confidence thresholds just to force actions; fine-tune a detector on actual game frames before relying on fully autonomous play.

The current runtime drives the left virtual joystick itself. While carrying the ball, it initially steers toward the calibrated attack direction; while chasing or pressing, it steers toward the observed ball position. This is a first-pass movement policy, not a complete football strategy. The floating-stick anchor/radius must be verified on the OnePlus Nord 4 before unattended matches.

Manager Mode intentionally emits no individual-player controls because that mode has no manual player joystick; it requires tactical decisions rather than movement gestures. The visible CLEAR button is used only for defensive clearance. Shooting, free kicks, penalties, throw-ins and goal kicks are not automated by the supplied profile. Corner receiver selection is a first-pass estimate and must be validated during a live corner.
