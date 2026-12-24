# FC Mobile engine foundation

This module is the first game-specific layer being added on top of FGA's Android infrastructure.

## Implemented foundation

- Defines explicit FC Mobile modes: Head-to-Head, VS Attack and Manager.
- Classifies high-level match phases from semantic screen signals.
- Accepts normalized observations from a future gameplay-state vision adapter.
- Produces conservative action proposals using a pure Kotlin decision engine.
- Models tap, hold, directional swipe and virtual-joystick movement as separate input types.
- Converts a sufficiently confident arrow hint into a directional swipe; ambiguous hints fall back to tap.
- Dispatches normalized gesture commands through FGA's existing Accessibility and Shizuku gesture backends.
- Adds long-press support to both Android gesture backends.
- Recognizes FC Mobile's foreground package alongside the existing FGO packages without removing FGO detection.
- Adds an OpenCV template-matching detector for calibrated button and directional-arrow templates.
- Adds bounded multi-match templates for the ball, controlled player, teammates and opponents.
- Connects FGA's screenshot service to the detectors through a one-frame HUD scanner.
- Detects result, pause, replay, kickoff, clock, scoreboard and gameplay-HUD signals from templates.
- Converts normalized entity detections into a first-pass match observation using calibrated pitch bounds and attack direction.
- Adds a frame observer that connects capture, detection, match-phase classification and tactical observation for one frame.
- Maps tactical actions to detected controls, resolves joystick direction from the ball/player vector, and exposes a confidence-gated one-action dispatcher.
- Adds a conservative corner-kick target selector that chooses a clearly detected teammate in the penalty area and rejects ambiguous or tightly marked candidates.
- Includes unit tests for decision rules, gesture planning and corner-target selection.

## Gesture model

`FootballTemplateDetector` matches button templates against a captured frame. Optional arrow templates are checked inside the matched button region. A detected control is returned with normalized center and size, plus an optional directional hint.

`ControlGesturePlanner` converts that observation into a semantic command. `FootballGestureExecutor` maps normalized coordinates to the supplied display dimensions and calls FGA's existing gesture service. Button swipes use the detected button center and bounds. Joystick movement requires an explicit direction; without one, the planner returns `NO_OP` rather than guessing. The supplied screen dimensions must match the coordinate space used by the screenshot capture.

## Reference screenshots supplied for this device\n\nThe supplied live-play screenshot is 2048×916 and confirms the current Russian control layout: `АВТО` at lower left, the minimap near the lower center, `ВРАЗРЕЗ` and `ВЫБИТЬ` on the right, and `ПАС` plus `РЫВОК И НАВЫК` at lower right. The `ПАС` control has visible left/right directional markers; `ВРАЗРЕЗ` has vertical markers. These are calibration references only, not fixed tap coordinates. The actual detector must locate each control and its arrow markers on every frame because scaling, safe-area offsets and UI changes can move them.\n\nThe supplied corner-kick screenshot is a separate set-piece camera state. It does not show the normal live-play control cluster. During this state the intended interaction is to identify a teammate in the penalty area and tap that player's on-screen position. The new `CornerKickPlanner` ranks only candidates already classified as teammates, inside a calibrated penalty-area region and sufficiently separated from opponents; if the best candidate is not clearly better than the next one, it returns no selection. The screenshot alone is not enough to reliably label all players or calibrate the penalty-area projection, so this path still needs player/team recognition and a corner-specific screen-state template.\n\nTemplates must be captured from the actual FC Mobile version and the user's control layout. No fixed button positions or screen dimensions are hard-coded. Ball/player location and possession are still template-based first-pass estimates; animated sprites, occlusion, camera zoom and overlapping players can cause missed or incorrect detections. Pitch bounds and attack direction must be calibrated for the current side and camera view. Match-phase signal templates also need to be calibrated; missing signals resolve to UNKNOWN rather than assuming active play.

## Remaining integration work

- Load and manage user-calibrated FC Mobile button and arrow templates.
- Add a continuous screenshot/control loop with safe scheduling and cancellation.
- Replace or augment template matching with robust tracking for animated ball/player sprites and occlusion.
- Detect match phase and identify attack direction reliably after side changes.
- Connect observations to the decision engine and apply confidence gates before dispatch.
- Test capture, gesture timing, rotation and coordinate calibration on the OnePlus Nord 4.

The original FGA scripts remain FGO-specific. This branch does not yet run a complete FC Mobile match autonomously, and no APK has been verified on a device.

## Safety and reliability

- Unknown screen state or possession resolves to `WAIT`.
- Unknown controls are not assigned guessed coordinates.
- Ambiguous arrow recognition does not trigger a directional swipe.
- A joystick command without an explicit direction resolves to `NO_OP`.
- No action is proposed outside active play.
- The engine never starts a match or navigates menus.
