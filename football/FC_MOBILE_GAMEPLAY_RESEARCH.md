# FC Mobile gameplay research baseline

Research snapshot: 24 December 2026. Target game version: FC Mobile 27 (the current season shown by EA's official site at the time of research).

This document separates confirmed game mechanics from implementation assumptions. It is not a promise that every legacy FIFA Mobile control description is unchanged in FC Mobile 27.

## 1. Modes and automation scope

### Head to Head (H2H)
- Real-time match: direct movement, passing, shooting and defending controls are relevant.
- The current FC Mobile 27 HUD includes a movement stick, contextual action buttons, match clock/score, radar and an in-match Game Plan selector.
- Game Plans can change formation and mentality during H2H. EA documents five mentalities: Ultra Defensive, Defensive, Balanced, Attacking and Ultra Attacking. Their effects include pressing, defensive line, attacking runs and team width.
- Game Plans are not available in VSA or Manager Mode.
- H2H is the first target for the vision-to-gesture loop because its on-pitch actions are directly controlled.

### VS Attack (VSA)
- Treat as an attack-chance mode, not a full H2H simulation.
- Do not issue H2H-style defensive actions when the observation indicates opponent possession.
- Prioritize quick chance execution: identify the controlled attacker, nearby defenders, target lane and shooting opportunity.
- The existing decision layer uses a conservative WAIT for opponent possession. Full VSA chance-state recognition still needs screenshots and calibration.

### Manager Mode
- Match play is AI-simulated and does not use direct on-pitch joystick/button control in the same way as H2H.
- The decision engine must not send player movement, passing or shooting gestures in this mode.
- Tactical recommendations/settings are a separate future feature; H2H Game Plans must not be assumed available in Manager Mode.

## 2. Controls and gesture semantics

EA's legacy official controls guide remains useful for the semantic mapping below, but button names/layout and availability must be confirmed against the current user's live HUD and settings.

| Intent | Button gesture | Implementation |
|---|---|---|
| Ground pass | Tap/hold PASS; longer hold changes receiver/distance | PASS tap/hold; hold duration needs calibration |
| Pass-and-go | PASS + swipe down | PASS + DOWN |
| Lob pass | PASS + swipe up | PASS + UP |
| Ground through pass | Tap/hold THROUGH | THROUGH tap/hold |
| Lob through pass | THROUGH + swipe up | THROUGH + UP |
| Driven ground pass | PASS + swipe right | PASS + RIGHT |
| Driven lob pass | PASS + swipe left | PASS + LEFT |
| Cross | PASS + swipe up in crossing zone | PASS + UP |
| Ground cross | PASS + swipe left | PASS + LEFT |
| Low cross | PASS + swipe right | PASS + RIGHT |
| Regular shot | Tap/hold SHOOT; gesture shot is a straight swipe toward goal | SHOOT tap/hold or calibrated pitch swipe |
| Finesse shot | SHOOT + swipe down; gesture version is curved | SHOOT + DOWN; curved swipe not yet modelled |
| Chip shot | SHOOT + swipe up | SHOOT + UP |
| Fake shot | SHOOT + swipe left | SHOOT + LEFT |
| Sprint | Hold SPRINT & SKILL | calibrated hold |
| Skill move | Tap skill control; directional variants depend on current control UI | not selected from a passive arrow marker |
| Press/mark | Hold sprint/tackle near opponent or tap opponent dribbler | requires reliable player detection |
| Contain | Move stick to influence approach without committing to tackle | joystick vector |
| Player switch | SWITCH button or tap teammate | switch/tap requires player classification |
| Corner delivery | Tap a receiver on the pitch | corner target tap, only after set-piece state confirmation |
| Slide tackle | Swipe while defending in gesture controls, or use the relevant button where present | needs calibrated field gesture/button |
| Second defender | Double tap field in legacy gesture controls | not yet implemented as a timed double tap |
| Goalkeeper rush | Tap goalkeeper in legacy gesture controls | requires goalkeeper detection |

Important: the right-side contextual control is one physical target whose label/action changes with the match context: CLEAR while defending, SHOOT while attacking. The target is detected once as CLEAR_BALL_BUTTON; the decision layer chooses defensive clearance or a shot based on possession and field context. An arrow marker alone is never an instruction to swipe. Directional shot/pass variants are sent only when the tactical layer explicitly requests them. For the shoot control, EA documents right=Power Shot, down=Finesse and up=Chip; left remains the separate Fake Shot feint.

## 3. Set pieces

### Corner
- EA's official set-piece guide describes selecting the receiver by tapping the teammate on the pitch.
- The correct automation path is: detect corner state -> locate teammate candidates -> rank a target -> tap the teammate's visible position.
- Candidate ranking may consider confidence, penalty-area membership and separation from defenders.
- FC Mobile 27 changed corner positioning based on team mentality, so player locations and candidate distributions are dynamic. Fixed coordinates or a memorized target are unsafe.

### Other set pieces
- Free kicks and penalties use swipe trajectories; speed affects shot power. Curved swipes are used for finesse trajectories.
- Goal kicks can target a teammate or use a directional swipe for distance.
- Throw-ins can target a receiver by button aim or by tapping a teammate.
- These need separate state detection and are not yet integrated into the decision loop.

## 4. FC Mobile 27 gameplay changes that affect policy

EA's 26/27 updates describe:
- Incisive Through Pass: improved through-ball target selection and lead distance.
- Dead Ball: free kicks gain improved curl, pace, dip and control.
- Finesse-shot foot selection and animations have changed.
- Short-range headers were improved.
- Bruiser affects ball protection while dribbling.
- Manager Mode shooting decisions were tuned to reduce poor long-range attempts.
- Teammate defensive positioning was adjusted.
- Offside runs stop earlier to reduce unnecessary offside calls.
- Corner positioning varies with the selected mentality.
- H2H Game Plans alter pressing, defensive baseline, attacking runs and width.

These changes imply that the autopilot should reason from observed player positions, body orientation, space, pressure and mode context rather than relying on a fixed sequence of taps.

## 5. User settings to calibrate before automation

Recommended initial calibration for the user's control layout:
- Landscape orientation; capture the full game area.
- Radar ON, visual feedback ON.
- Keep the same button size/spacing and virtual-stick settings during calibration and play.
- Record whether Advanced Passing is ON.
- Record whether Tap/Double-Tap Gesture Passes is ON.
- Record whether Auto Play, Auto-Pass and Shoot, Crossing Assistance and Player Auto-Switch are ON.
- Record whether the attack direction changes at half-time.
- Capture both attack and defense HUDs, corner, throw-in, free kick, penalty, pause and result screens.

Settings recommendations are not hard-coded: the app must read/ask the user to confirm them because the controls and gesture interpretation depend on these options.

## 6. Android capture and gesture constraints

- Screen capture uses Android MediaProjection and requires explicit user consent for each projection session on modern Android.
- MediaProjection must run in a foreground service of type `mediaProjection`; capture dimensions may change when the selected content or orientation changes.
- Touch dispatch via AccessibilityService requires `canPerformGestures` and uses `dispatchGesture`.
- The app must re-check current frame dimensions and coordinate transforms; a 2048x916 reference screenshot is a calibration source, not a universal device coordinate system.

## 7. Implementation status

Implemented in this branch:
- Mode-specific guardrails: Manager Mode never emits direct on-pitch actions; VSA does not emit H2H defensive controls for opponent possession.
- Contextual CLEAR/SHOOT button routing from the same detected control.
- Four attacking shot choices: standard, finesse, chip and power; Fake Shot remains a separate feint action.
- Explicit gesture mappings for directional passing and shooting variants.
- Arrow markers alone no longer force a swipe; a directional action must be selected by policy.
- Screenshot-derived broad HUD search windows and corner target candidate/ranking/tap interfaces.

Not yet implemented:
- A production player/ball detector robust to animation, scaling, snow/weather, camera movement and occlusion.
- Team/possession classification validated on device.
- A complete state machine for H2H, VSA, corners, free kicks, throw-ins and penalties.
- A live control UI, user calibration wizard, safe start/stop controls and continuous loop.
- Device testing on OnePlus Nord 4 / Android 16.
- Verified APK build.

## Sources

- EA FC Mobile 27 patch notes: https://www.ea.com/sports/news/fc-mobile-27-update
- EA FC Mobile 27 Game Plans Deep Dive: https://www.ea.com/games/ea-sports-fc/fc-mobile/news/fcm27-game-plans-deep-dive
- EA FC Mobile 26 Gameplay Deep Dive: https://www.ea.com/games/ea-sports-fc/fc-mobile/news/fc-mobile-26-update-gameplay
- EA official Button Controls guide (legacy FIFA Mobile reference): https://www.ea.com/news/gameplay-guide-button-controls
- EA official Impact Controls / Power Shot guide: https://careers.ea.com/games/ea-sports-fc/fc-mobile/news/fc-mobile-gameplay-deep-dive
- EA official Gesture Controls guide (legacy FIFA Mobile reference): https://www.ea.com/ea-originals/news/gameplay-controls-guide-gesture-controls
- EA official Set Pieces guide: https://www.ea.com/inside-ea/news/gameplay-controls-guide-set-pieces
- FC Mobile LABO control settings guide (community reference): https://fcm-labo.com/fc-mobile/beginner-guide/best-control-settings/
- FC Mobile LABO H2H guide (community reference): https://fcm-labo.com/fc-mobile/game-modes/head-to-head/
- Android MediaProjection documentation: https://developer.android.com/media/grow/media-projection
- Android AccessibilityService API: https://developer.android.com/reference/android/accessibilityservice/AccessibilityService
