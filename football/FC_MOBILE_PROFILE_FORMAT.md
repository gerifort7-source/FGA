# FC Mobile calibration profile (version 1)

The FC Mobile runtime requires an imported profile. HUD locations, player kits, camera zoom and display scaling vary; fixed action-button coordinates are not safe.

Import a ZIP from the FC Mobile Assistant home screen. The ZIP must contain `profile.json` at its root and PNG templates for each referenced image. The installer rejects path traversal, more than 100 files, or more than 60 MiB of expanded data.

## Stick calibration — do not rely on a missing game setting

The assistant does **not** require a menu switch named “Floating Virtual Stick”. FC Mobile versions and control layouts can differ, so do not search for or enable a setting that is not present in your game.

The profile's `anchorX` and `anchorY` must match the actual left-stick touch point in a live match screenshot on the target phone. The assistant places one touch at that anchor, drags the same finger in the requested direction, and holds it for `moveDurationMs`. `radiusX` and `radiusY` define the drag travel range. Incorrect anchor or radius values will result in accepted Android gestures that do not move a player.

Do not use the example coordinates as a verified OnePlus Nord 4 calibration. They are illustrative defaults and must be measured from the user's actual game HUD.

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

`virtualJoystick.mode` describes the profile's calibration mode; it is not a request to enable a named setting inside FC Mobile. `anchorX` and `anchorY` define where the first touch is created. `radiusX` and `radiusY` define the directional drag range. `moveDurationMs` controls how long the finger remains down while moving. For `FIXED` mode, a separate `VIRTUAL_JOYSTICK` image template must be included in `controls`. Neither mode is calibrated for a real device until its touch point and travel range have been checked in-game.

The `CLEAR_BALL_BUTTON` entry represents only the visible clearance control. A separate `SHOOT_BUTTON` entry may be added when a screenshot captures that control; it is optional during profile import, but shooting decisions safely become NO_OP until the template is present.

## Current limitations

This profile format is a calibration interface, not a pre-trained model. Template matching can fail when sprites animate, overlap, rotate or change scale. The generic COCO detector can also miss FC Mobile's stylized graphics. Do not lower confidence thresholds just to force actions; fine-tune a detector on actual game frames before relying on fully autonomous play.

The current runtime drives the left virtual joystick itself. While carrying the ball, it initially steers toward the calibrated attack direction; while chasing or pressing, it steers toward the observed ball position. This is a first-pass movement policy, not a complete football strategy. The joystick anchor/radius must be verified on the actual OnePlus Nord 4 game screen before unattended matches.

Manager Mode intentionally emits no individual-player controls because that mode has no manual player joystick; it requires tactical decisions rather than movement gestures. The visible CLEAR button is used only for defensive clearance. Shooting, free kicks, penalties, throw-ins and goal kicks are not automated by the supplied profile. Corner receiver selection is a first-pass estimate and must be validated during a live corner.
