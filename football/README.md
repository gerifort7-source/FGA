# FC Mobile Assistant — runtime foundation

This branch adds a standalone Android application variant and the first end-to-end FC Mobile perception/decision/input loop on top of FGA's Android infrastructure.

## Implemented

- Explicit H2H, VS Attack and Manager mode identifiers; Manager Mode returns WAIT because players are AI-controlled.
- A foreground Android service which requests MediaProjection consent, captures frames and runs the FC Mobile loop.
- The service waits until `com.ea.gp.fifamobile` is foreground. Accessibility window-state events are observed across packages so switching to another app clears the FC Mobile flag and stops the loop.
- FC Mobile capture uses the full landscape frame without the FGO-specific image scale; FGO continues to use its original scale by default.
- ZIP profile import validates paths, file count, expanded size, template image references and normalized pitch/set-piece bounds.
- OpenCV template detection for controls, directional arrows, ball, selected player, teammates, opponents and optional match-state markers.
- A first-pass observation builder estimates possession, attack progress, pressure, teammate availability and danger near own goal.
- A deterministic tactical policy maps observations to action intents, and a one-frame controller maps those intents to detected controls.
- The yellow `АВТО` Auto Play indicator is detected separately; the game AI is left to move the active player when Auto Play is enabled. The assistant does not fake movement by holding Sprint when no joystick is visible.
- Accessibility input supports tap, hold, directional swipe and explicit joystick movement. The Android adapter waits for gesture completion or failure.
- A match phase must be confirmed on two consecutive frames before any input is sent; repeated identical actions are throttled, and a corner receiver is selected at most once while the corner phase remains active.
- Corner target selection ranks visible teammates inside a calibrated penalty area and rejects ambiguous or tightly marked candidates.
- Search regions for the four visible right-side controls are calibrated from the supplied 2048×916 H2H screenshot; actual tap positions are still detected from each current frame.
- Unit tests cover the pure Kotlin decision, gesture, action-mapping, observation and corner-planning components.

## Device calibration supplied separately

The OnePlus Nord 4 profile ZIP is assembled from the two 2048×916 screenshots supplied in chat. It contains templates for the visible PASS, THROUGH, CLEAR and SPRINT controls, the visible arrows around PASS/THROUGH, two ball examples, the selected player, teammates, opponents, and a corner-camera selector marker. Import the ZIP in the app; the templates are not compiled into the APK.

The supplied H2H screenshot shows the `ВЫБИТЬ` (CLEAR) button, not a dedicated `УДАР` (SHOOT) button. The user must turn Auto Play OFF so the left virtual joystick is available. The mapper therefore does not reuse CLEAR as SHOOT. Standard, finesse, chip, power and fake shots remain disabled until a separate `SHOOT_BUTTON` template is captured and imported.

## Known limitations — not a finished autonomous player yet

- Object recognition is template matching, not a trained/temporal player detector. Animation, occlusion, kit variation, zoom or camera movement can cause missed detections and false matches.
- The current movement fallback holds the visible sprint/skill button because the supplied HUD has no persistent joystick glyph. It is not proof of reliable directional movement. A confirmed movement control/gesture is still needed.
- The corner state uses a first-pass camera selector marker and needs validation on a live corner before relying on receiver selection.
- Free kicks, penalties, throw-ins, goal kicks, pause/result screens and halftime attack-direction reversal are not fully automated.
- VSA has guardrails but has not been validated end-to-end. Manager Mode does not issue direct player controls.
- A successful CI APK build does not replace installation, calibration and live testing on the OnePlus Nord 4.

## Safety behavior

- No input is sent until the user grants screen-capture permission and enables the Android Accessibility Service.
- The service only dispatches while FC Mobile is the foreground package.
- Leaving FC Mobile stops the loop and closes screen capture.
- Unknown phase, unknown possession, missing controls, unavailable requested arrow direction or low confidence resolve to WAIT/NO_OP.
- The service does not start matches or change game modes; the user starts the match.
- No touch coordinates are hard-coded; only broad detector search windows are calibrated from the supplied screenshot.

## Further references

- [FC Mobile profile format](FC_MOBILE_PROFILE_FORMAT.md)
- [FC Mobile gameplay research](FC_MOBILE_GAMEPLAY_RESEARCH.md)
