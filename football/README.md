# FC Mobile engine foundation

This module is the first game-specific layer being added on top of FGA's Android infrastructure.

## Scope of this increment

- Defines explicit FC Mobile modes: Head-to-Head, VS Attack and Manager.
- Classifies high-level match phases from semantic screen signals.
- Accepts normalized observations from a future OpenCV vision adapter.
- Produces conservative action proposals using a pure Kotlin decision engine.
- Models tap, hold, directional swipe and virtual-joystick movement as separate input types.
- Converts a sufficiently confident arrow hint on a control into a directional swipe command.
- Dispatches normalized gesture commands through FGA's existing Accessibility and Shizuku gesture backends.
- Includes an OpenCV template-matching detector for calibrated button and directional-arrow templates.
- Includes unit tests for decision rules and gesture planning.

## Gesture model

The future vision layer must identify the control region and, where present, the arrow direction. A directional arrow is not treated as decoration: if its recognition confidence passes the configured threshold, the planner emits a swipe in that direction. A weak or ambiguous arrow falls back to a normal tap rather than guessing.

The virtual joystick is handled as a continuous movement command, not as a button tap. The Android input adapter must later translate this semantic command into a calibrated touch path and release it safely. Hold duration is explicit; it is not guessed from a screenshot.

## Deliberate boundaries

This increment does **not** yet inspect pixels, recognize FC Mobile controls, dispatch Android gestures, or run matches unattended. The original FGA services are still configured around FGO package detection and FGO automation scripts. Those integrations must be adapted separately and tested on the target OnePlus Nord 4.

The decision and gesture-planning layers are Android-free so their behavior can be tested without a device. A later vision adapter will convert captured frames into ScreenSignals, MatchObservation and detected control hints; a separate Android control adapter will map approved commands to calibrated screen controls.

## Safety and reliability

- Unknown screen state or possession resolves to WAIT.
- Unknown controls are not assigned guessed coordinates.
- Ambiguous arrow recognition does not trigger a directional swipe.
- No action is proposed outside active play.
- The engine never starts a match or navigates menus.
- Screen coordinates and action durations are not guessed in this module.
