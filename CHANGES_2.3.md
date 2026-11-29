# Changes in 2.3 (landscape gameplay + direct absolute steering)

Files changed: `game/SnakeGame.kt` (single pending request, latest valid wins), `game/TurnTiming.kt` (new), `ui/GameViewModel.kt` (early-step rule),
`controls/SwipeMath.kt` (new), `controls/Gestures.kt` (32 dp, dominant axis, parameters), `controls/DirectionPad.kt` (adaptive button size),
`ui/GameScreen.kt` (landscape layout, 32 dp diagonal-tolerant swipes), `ui/AudioMenu.kt` (landscape: board left, menu right), `ui/OrientationController.kt` (new),
`ui/AppRoot.kt` (apply / restore orientation), `AndroidManifest.xml` (configChanges). Tests: `SnakeGameTest`, `DirectionControlTest`, `SwipeMathTest`,
`TurnTimingTest`, `OrientationControllerTest`.

Bugs found while doing this
* The old 2-slot queue checked a new swipe against the LAST QUEUED direction, so RIGHT -> UP then LEFT (before the tick) was accepted as UP, LEFT and the snake
  took two turns; a stale queued turn could also fire after the player changed their mind. Replaced by one pending request validated against the real heading.
* The old swipe rule rejected movements that were not at least 1.4x longer on one axis, so diagonal-ish normal finger movement was often ignored in gameplay.
* A rotation without `configChanges` would have recreated the activity, stopped and restarted the audio engine and paused the game. Handled by `configChanges`.
* In landscape the 88 dp pad plus buttons could not fit short screens, and menus with the board header left almost no room for the list. Both made adaptive.

Not done / unchanged: no APK was built, no tests were run, nothing was tested on a device (no compiler or Android SDK in the authoring sandbox).
The v2.2 native HRTF patch is included unchanged and is also unbuilt.
