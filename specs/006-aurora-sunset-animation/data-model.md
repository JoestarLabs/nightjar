# Data Model: Aurora Sunset Warning Animation

## Entities

### `SunsetAnimation` (enum, `app/src/main/java/com/bl4ckswordsman/nightjar/data/TimerPreferences.kt`)

| Value | `id` | Label (EN) | Label (SV) | Notes |
|---|---|---|---|---|
| `OFF` | `"off"` | Off | Av | Disables overlay |
| `FLUID_LIQUID` | `"fluid_liquid"` | Fluid liquid (Default) | Flytande vätska (Standard) | Default |
| `AURORA` | `"aurora"` | Aurora | Norrsken | **New** |
| `MATERIAL_SHAPES` | `"material_shapes"` | Material shapes | Materialformer | Existing |
| `SNOWFLAKES` | `"snowflakes"` | Snowflakes | Snöflingor | Existing |
| `CLASSIC_WAVE` | `"classic_wave"` | Classic wave | Klassisk våg | Existing |

- **Persistence**: Stored as `stringPreferencesKey("sunset_animation")` in Jetpack DataStore. `SunsetAnimation.fromId("aurora")` resolves to `SunsetAnimation.AURORA`. Existing persisted preferences remain valid with zero migration.

### `AuroraDynamics` (`app/src/main/java/com/bl4ckswordsman/nightjar/ui/components/aurora/AuroraDynamics.kt`)

Pure-Kotlin simulation state updated once per vsync frame:

| Field | Type | Range / Unit | Description |
|---|---|---|---|
| `parallaxX` | `Float` | `[-1.5f, 1.5f]` (target `[-1f, 1f]` + spring overshoot) | Horizontal parallax offset |
| `parallaxY` | `Float` | `[-1.5f, 1.5f]` | Vertical parallax offset |
| `lean` | `Float` | `[-0.35f, 0.35f]` rad | Smoothed gravity-aligned ray lean |
| `substorm` | `Float` | `[0f, 1f]` | Decaying shake-triggered flare energy |
| `time` | `Float` | `>= 0f` sec | Accumulated shader clock modulated by progress & substorm |

**Invariants**:
- `dtSec` is clamped to `[0.001f, 0.05f]` so background/frame stalls never destabilize the spring.
- `lean` unwraps `gravityAngleRad` across `±π` before smoothing, then clamps to `±MAX_LEAN_RAD (0.35f)`.
- `substorm` triggers only when `hypot(linAx, linAy) > 6.0f` and `cooldownRemaining <= 0f`, setting `cooldownRemaining = 0.40f`.
- `auroraIntensity(progress, substorm)` and `auroraEdgeY(progress)` are monotonically non-decreasing in `progress ∈ [0f, 1f]`.
