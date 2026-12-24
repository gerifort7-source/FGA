# FC Mobile engine foundation

This module is the first game-specific layer being added on top of FGA's Android infrastructure.

## Scope of this first increment

- Defines explicit FC Mobile modes: Head-to-Head, VS Attack and Manager.
- Classifies high-level match phases from semantic screen signals.
- Accepts normalized observations from a future OpenCV vision adapter.
- Produces conservative action proposals using a pure Kotlin decision engine.
- Includes unit tests for the fail-safe and first tactical rules.

## Deliberate boundaries

This increment does **not** yet inspect pixels, identify FC Mobile controls, dispatch gestures, or run matches unattended. The original FGA services are still configured around FGO package detection and FGO automation scripts. Those integrations must be adapted separately and tested on the target OnePlus Nord 4.

The decision engine is intentionally Android-free so that its behavior can be tested without a device. A later vision adapter will convert captured frames into `ScreenSignals` and `MatchObservation`; a separate control adapter will map approved actions to calibrated screen controls.

## Safety and reliability

- Unknown screen state or possession resolves to `WAIT`.
- No action is proposed outside active play.
- The engine never starts a match or navigates menus.
- Screen coordinates and action durations are not guessed in this module.
