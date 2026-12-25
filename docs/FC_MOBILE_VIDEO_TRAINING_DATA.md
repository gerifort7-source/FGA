# FC Mobile gameplay knowledge and training-data plan

This document records official gameplay-control sources for the FC Mobile agent. It is a source-grounded behavior specification, not a claim that the policy has already been trained.

## Official sources

1. EA SPORTS FC Mobile / EA Help verified YouTube tutorial: https://www.youtube.com/watch?v=0SpKwOPGxX0
   - "FC Mobile Tips and Tricks – How to pass and create chances" (published 2026-04-24).
   - Topics: practice arena, aiming and pass power, selecting receiver, ground pass vs through ball, lob passes/crosses, tap passing and gesture controls.
2. EA SPORTS official gameplay button-controls guide: https://www.ea.com/news/gameplay-guide-button-controls?isLocalized=true
   - Button press/hold and swipe combinations for passing, shooting, dribbling, defending, player switching and tactics.
3. EA SPORTS official set-pieces guide: https://www.ea.com/ea-originals/news/gameplay-controls-guide-set-pieces
   - Corners, free kicks, penalties, goal kicks and throw-ins.
4. EA SPORTS FC Mobile official YouTube channel tutorial series: https://www.youtube.com/watch?v=pDJGA2o4FIw
   - "Welcome to FIFA Mobile | Team Basics" (2022). Historical reference only; verify controls against current game version.
5. Current EA FC Mobile guide hub: https://www.ea.com/games/ea-sports-fc/fc-mobile/features/guide

## Behavior rules extracted from official controls

- Left virtual stick: continuous direction vector; do not model as a tap. Calibrate its center, radius, dead zone and screen orientation from the actual device HUD.
- Ground pass: tap/hold PASS; longer hold changes power/receiver selection.
- Pass-and-go: hold PASS and swipe down.
- Lob pass: hold PASS and swipe up.
- Ground through pass: hold THROUGH.
- Lob through pass: hold THROUGH and swipe up.
- Trigger run: hold THROUGH and swipe up toward the intended lane/teammate; only enable after the HUD gesture is calibrated.
- Shot: press/hold SHOOT; finesse = swipe down; chip = swipe up; fake shot = swipe left.
- Sprint dribble: hold SPRINT & SKILL; skill move: tap SPRINT & SKILL.
- Defending: contain uses the left stick; press marking uses SPRINT & TACKLE while directing the stick toward the ball carrier; second defender is a separate toggle; GK rush uses SECOND DEFENDER plus swipe down.
- Corner: tap a visible teammate/receiver to target the delivery. Do not blindly swipe or choose a receiver without detecting teammate candidates.
- Penalty/free kick/goal kick/throw-in have distinct screen states and gesture semantics; route them through dedicated state handlers, never the open-play policy.

These rules must be treated as candidate mappings. FC Mobile UI layouts, localization, button visibility, advanced-passing settings and seasonal updates can change them. The agent must calibrate against the user's live HUD and abstain if a control is not detected.

## Training data required

Tutorial videos explain controls but generally do not provide synchronized labels for every frame, player identity, ball ownership, intended action, gesture start/end coordinates or successful outcome. Therefore they are suitable for extracting a symbolic control/strategy knowledge base, not sufficient alone to train a reliable end-to-end match policy.

For supervised training, collect short user-owned gameplay recordings from Practice Arena and real matches. For each clip, annotate:
- frame timestamp and game mode;
- phase: open play, corner, free kick, penalty, throw-in, goal kick, replay, pause, result;
- controlled team and possession: ours, opponent, loose, unknown;
- ball centre and confidence;
- player bounding boxes, team/kit class, selected-player marker;
- HUD control boxes and enabled/disabled state;
- action label and gesture: joystick vector/duration, button, tap/hold duration, swipe path;
- outcome: pass completed/intercepted, shot on target/blocked/missed, tackle won/missed, possession retained/lost;
- annotator confidence and whether the action was safe to execute.

Use split-by-match/player/video, not random frame split, to avoid leakage. Keep a held-out test set from different matches and camera scenes.

## Suggested JSONL annotation

Each line is one timestamped decision sample. Coordinates are normalized to [0,1] relative to the captured landscape frame.

```json
{
  "clip_id": "practice_001",
  "timestamp_ms": 1240,
  "mode": "H2H",
  "phase": "IN_PLAY",
  "possession": "PLAYER",
  "ball_xy": [0.61, 0.48],
  "selected_player_xy": [0.55, 0.52],
  "teammates": [],
  "opponents": [],
  "hud": {
    "joystick": [0.12, 0.78, 0.18, 0.25],
    "buttons": {}
  },
  "action": {
    "type": "JOYSTICK",
    "vector": [0.7, -0.2],
    "duration_ms": 220
  },
  "outcome": "ADVANCED_WITH_POSSESSION",
  "confidence": 0.9
}
```

## Model development stages

1. HUD and object perception: fine-tune or replace the generic detector using licensed/user-provided FC Mobile screenshots. Add separate classifiers for kit/team identity, selected-player marker, ball and HUD controls.
2. State estimation: track ball and players over time; infer possession and phase with temporal smoothing.
3. Action imitation: train a small policy from annotated state/action sequences. Start with supervised classification/regression for joystick vector, button and gesture duration.
4. Offline evaluation: compare action predictions to held-out human demonstrations; measure action accuracy, joystick-vector error, phase confusion, possession errors and unsafe-action rate.
5. Practice Arena validation: run in observation-only mode first, then single-action assisted mode. Enable autonomous control only after stable thresholds and a manual emergency stop.
6. H2H/VSA evaluation: measure outcomes across many matches; do not optimize only for wins, and do not claim universal winning capability.

## Safety and runtime constraints

- Unknown phase, uncertain possession, missing HUD controls or low confidence => WAIT/NO_OP.
- Never send a gesture if its target control cannot be localized in the current frame.
- Use an explicit stop/pause control and rate-limit actions.
- Do not use Manager Mode as if it were directly controllable player gameplay.
- Keep video files out of Git; store source URLs, timestamps, labels and user-authorized datasets separately.
- Do not redistribute or bulk-download copyrighted video footage without permission. Use the official tutorials as references and create training samples from recordings the user owns or is authorized to process.
