# FC Mobile calibration profile (version 1)

The FC Mobile runtime intentionally refuses to tap when this profile is absent or incomplete. HUD locations, player kits, camera zoom and display scaling vary; fixed coordinates are not safe.

Import a ZIP from the FC Mobile Assistant home screen. The ZIP must contain `profile.json` at its root and PNG templates in the paths referenced by the manifest. The installer rejects path traversal, more than 100 files, or more than 60 MiB of expanded data.

## Required captures

Capture from the actual game on the target phone, in landscape, using the same control layout that will be used in matches. The runtime normalizes compatible landscape frames to the 2048×916 reference size before matching; frames with an aspect ratio more than 4% from the reference are rejected to prevent coordinate drift.

- Controls in the supplied OnePlus Nord 4 screenshot: pass, through ball, the right-side CLEAR button and sprint/skill. The screenshot does not show a dedicated SHOOT button, so this profile does not include one. The runtime requires a separate SHOOT_BUTTON template before it can perform shots; it will never relabel the visible CLEAR button as SHOOT.
- Objects: ball, controlled player, teammate and opponent. Player crops should include enough jersey/outline detail to distinguish teams; prepare more than one object template when animation or camera scale changes.
- Signals are optional. Add only clearly unique screen markers captured from the target phone. The current OnePlus Nord 4 profile includes a corner-selector arrow marker from the corner camera. Free kick, penalty, throw-in, goal-kick, pause and result markers must be captured separately before those states can be distinguished reliably.
- Pitch bounds: normalized playable-field rectangle in the screenshot (0.0–1.0).
- Attack direction: the direction your team attacks in the calibrated half.

Use tight crops around the visual target. Avoid including changing score digits, player names, timers or animated backgrounds in a template. A signal template should contain a stable icon/label, not the entire panel. More than one template of an object kind is allowed.

## JSON schema example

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
  "virtualJoystick": {
    "mode": "FLOATING",
    "anchorX": 0.15,
    "anchorY": 0.76,
    "radiusX": 0.04,
    "radiusY": 0.08,
    "moveDurationMs": 600
  },
  "preferredGoalZone": {
    "left": 0.84,
    "top": 0.38,
    "right": 0.94,
    "bottom": 0.62
  },
  "controls": [
    {"target": "PASS_BUTTON", "image": "controls/pass.png",
      "arrows": {"UP": "arrows/pass_up.png", "LEFT": "arrows/pass_left.png"}},
    {"target": "THROUGH_BALL_BUTTON", "image": "controls/through.png"},
    {"target": "CLEAR_BALL_BUTTON", "image": "controls/clear.png", "threshold": 0.72},
    {"target": "SPRINT_BUTTON", "image": "controls/sprint.png"}
  ],
  "objects": [
    {"kind": "BALL", "image": "objects/ball.png", "threshold": 0.86},
    {"kind": "CONTROLLED_PLAYER", "image": "objects/controlled.png", "threshold": 0.86},
    {"kind": "TEAMMATE", "image": "objects/teammate.png", "threshold": 0.86},
    {"kind": "OPPONENT", "image": "objects/opponent.png", "threshold": 0.86}
  ],
  "signals": [
    {"kind": "MATCH_CLOCK", "image": "signals/clock.png", "threshold": 0.84},
    {"kind": "SCOREBOARD", "image": "signals/scoreboard.png", "threshold": 0.84},
    {"kind": "GAMEPLAY_HUD", "image": "signals/hud.png", "threshold": 0.84},
    {"kind": "AUTO_PLAY_INDICATOR", "image": "signals/auto_play_indicator.png", "threshold": 0.91},
    {"kind": "PAUSE_PANEL", "image": "signals/pause.png", "threshold": 0.84},
    {"kind": "RESULT_PANEL", "image": "signals/result.png", "threshold": 0.84},
    {"kind": "REPLAY_INDICATOR", "image": "signals/replay.png", "threshold": 0.84},
    {"kind": "KICKOFF_OVERLAY", "image": "signals/kickoff.png", "threshold": 0.84},
    {"kind": "CORNER_KICK_OVERLAY", "image": "signals/corner.png", "threshold": 0.84},
    {"kind": "FREE_KICK_OVERLAY", "image": "signals/free_kick.png", "threshold": 0.84},
    {"kind": "PENALTY_OVERLAY", "image": "signals/penalty.png", "threshold": 0.84},
    {"kind": "THROW_IN_OVERLAY", "image": "signals/throw_in.png", "threshold": 0.84},
    {"kind": "GOAL_KICK_OVERLAY", "image": "signals/goal_kick.png", "threshold": 0.84}
  ]
}
```

All paths are relative to the ZIP root. Enums are case-sensitive. `mode` is one of `HEAD_TO_HEAD`, `VS_ATTACK`, `MANAGER`; `attackDirection` is one of `LEFT_TO_RIGHT`, `RIGHT_TO_LEFT`, `TOP_TO_BOTTOM`, `BOTTOM_TO_TOP`. All bounds must be normalized and have left < right, top < bottom. The penaltyArea is required for automatic corner-target selection; preferredGoalZone is optional. The CLEAR_BALL_BUTTON entry represents only the visible clearance control. A separate SHOOT_BUTTON entry may be added when a screenshot captures that control; it is optional during profile import, but shooting decisions safely become NO_OP until the template is present.

## Current limitations

This profile format is a calibration interface, not a pre-trained model. The repository does not include FC Mobile screenshots/templates because they must match the installed game version and the user's HUD. Template matching can fail when sprites animate, overlap, rotate or change scale; do not lower confidence thresholds just to force actions.

The current runtime drives the left virtual joystick itself. The supplied profile uses `FLOATING` mode, so the assistant starts a touch in the lower-left stick zone and keeps the finger down while dragging in the chosen direction. Do not enable Auto Play or Auto-Pass and Shoot. Keep `Game Controls` OFF so the virtual joystick remains on the left. The current starting anchor/radius are provisional and must be calibrated on the OnePlus Nord 4. Manager Mode intentionally emits no direct player controls. The visible CLEAR button is used only for defensive clearance under pressure near the own goal. The supplied screenshot does not contain a separate SHOOT control, so standard, finesse, chip, power and fake shots are disabled until a dedicated shoot-button template is calibrated. The gesture mapping code supports those shot gestures once that control is available. The OnePlus profile marks the corner camera with its lower-left selector arrow. Corner receiver selection uses the teammate/opponent candidate ranking to tap a clearly separated teammate inside the calibrated penalty area. This must be validated against a live corner before relying on it. Free kicks, penalties, throw-ins and goal kicks are not automated by the supplied profile. A successful APK build does not replace testing on the OnePlus Nord 4.
