# FC Mobile Assistant — manual-control runtime

This branch adds a standalone Android application variant and the first end-to-end FC Mobile perception/decision/input loop on top of FGA's Android infrastructure.

## Implemented

- The app lets the user choose Head to Head or VS Attack before capture starts. Both use direct manual left-stick controls; VSA movement is enabled only during the user's attacking phase. Manager Mode has no individual-player joystick and requires a separate tactics controller.
- An Android foreground service captures the game screen and runs the FC Mobile loop only while FC Mobile is the foreground app.
- FC Mobile capture uses the full landscape frame without FGO-specific image scaling. Compatible frames are normalized to the profile's 2048×916 reference size; incompatible aspect ratios fail closed.
- ZIP profile import validates paths, file count, expanded size, template image references, normalized pitch/set-piece bounds and virtual-stick parameters.
- OpenCV template detection for action buttons, directional arrows, selected player/team labels and optional match-state markers. A free RF-DETR Nano LiteRT model runs locally on the Android GPU (CPU fallback) to detect COCO person/sports-ball classes and fuse ball/player boxes into each frame.
- A first-pass observation builder estimates possession, attack progress, pressure, teammate availability and danger near own goal.
- A deterministic tactical policy maps observations to action intents and then to detected controls.
- Manual player movement uses the LEFT virtual joystick. The supplied profile uses Floating Virtual Stick mode: the runtime starts a touch in the lower-left control zone and keeps the finger down while dragging in the chosen direction. This is a sustained touch-drag, not Auto Play and not a Sprint-button substitute.
- Joystick drag duration and travel radius are profile-configurable. Repeated movement commands can continue steering in the same direction.
- Right-side action buttons remain separate: PASS, THROUGH, CLEAR and SPRINT. Shooting is blocked unless a dedicated SHOOT_BUTTON template is present.
- Accessibility input supports tap, hold, directional swipe and sustained joystick drag; the Android adapter waits for gesture completion or failure.
- Match phases require two consecutive detections before any input is sent. Repeated button presses are throttled, and a corner receiver is selected at most once while the corner phase remains active.
- Leaving FC Mobile stops the loop, closes screen capture and removes the foreground notification.

## Required FC Mobile settings

Set the following under Settings → Gameplay before arming the assistant:

- Floating Virtual Stick: ON.
- Game Controls: OFF, so the stick stays on the LEFT.
- Auto Play: OFF.
- Auto-Pass and Shoot: OFF.

The floating-stick anchor in the supplied OnePlus profile is a provisional starting point derived from public FC Mobile screenshots. It must be checked on the actual OnePlus Nord 4 before unattended use.

## Device calibration supplied separately

The OnePlus Nord 4 profile ZIP is assembled from the user's two 2048×916 screenshots. It contains templates for the visible PASS, THROUGH, CLEAR and SPRINT controls, visible arrows, ball/player examples for normal-play and corner-camera views, a corner-camera selector marker, and a FLOATING virtual-stick configuration. Import the ZIP in the app; the templates are not compiled into the APK.

The supplied H2H screenshot shows the `ВЫБИТЬ` (CLEAR) button, not a dedicated `УДАР` (SHOOT) button. The mapper never reuses CLEAR as SHOOT. Standard, finesse, chip, power and fake shots remain disabled until a separate `SHOOT_BUTTON` template is captured and imported.

## Known limitations — not a finished autonomous player yet

- RF-DETR Nano is pretrained on COCO real-world images, not FC Mobile game renders. It may fail to recognize stylized player sprites or the small game ball. The model currently supplies generic person/ball detections; team identity, selected-player identity and temporal tracking still depend on calibrated game-specific templates. Fine-tuning on FC Mobile screenshots is a separate required step for dependable play.
- Object recognition has no temporal tracker yet. Animation, occlusion, kit variation, zoom or camera movement can cause missed detections and false matches.
- The floating-stick anchor/radius is provisional. The first device test must confirm that the touch creates the joystick at the expected point and that the player's movement follows all eight directions.
- The current movement policy uses forward direction while carrying and the observed ball vector while chasing/pressing. It is an initial policy, not a complete football strategy.
- Defensive player switching still needs a calibrated SWITCH control or a validated auto-switch configuration; that is separate from Auto Play.
- The corner receiver selector is a first-pass estimate and requires live validation.
- Free kicks, penalties, throw-ins, goal kicks, pause/result screens and halftime attack-direction reversal are not fully automated.
- VSA has guardrails but has not been validated end-to-end. Manager Mode requires a tactics-focused controller because there is no individual-player joystick.
- A successful CI APK build does not replace installation, calibration and live testing on the OnePlus Nord 4.

## Safety behavior

- No input is sent until the user grants screen-capture permission and enables the Android Accessibility Service.
- The service only dispatches while FC Mobile is the foreground package.
- Unknown phase, unknown possession, missing controls, unavailable requested arrow direction or low confidence resolve to WAIT/NO_OP.
- No fixed touch coordinates for right-side buttons are hard-coded. The floating joystick anchor is stored in the calibration profile and must be verified on device.
- The service does not start matches or change game modes; the user starts the match.

## Further references

- [FC Mobile profile format](FC_MOBILE_PROFILE_FORMAT.md)
- [FC Mobile gameplay research](FC_MOBILE_GAMEPLAY_RESEARCH.md)
