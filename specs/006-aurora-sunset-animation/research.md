# Research: Aurora Sunset Warning Animation

## 1. Shader Architecture: Single-Pass `ShaderBrush` vs `RenderEffect`

- **Decision**: Render the aurora in a single full-screen `ShaderBrush(RuntimeShader)` pass inside `drawBehind`, rather than `CompositingStrategy.Offscreen` + `RenderEffect.createRuntimeShaderEffect`.
- **Rationale**: `FluidLiquidOverlay` needs a `RenderEffect` because it composites 220 particle sprites into an offscreen alpha buffer first and thresholds that buffer. An aurora needs no input texture—sky gradient, stars, and layered curtains can be evaluated analytically in one shader pass with zero input-texture sampling overhead.
- **Alternatives considered**:
  - Multi-pass Compose Canvas paths with `BlurMaskFilter` / gradients: higher CPU path tessellation cost, harder to achieve striated vertical rays and smooth 2D fBm folds.
  - `RenderEffect` on an empty `Box`: unnecessarily allocates/reads an input shader texture.

## 2. Reduced-Resolution Rendering

- **Decision**: Measure and lay out the shader `Box`/`Spacer` at reduced pixel dimensions (`0.5×` on `EffectsQuality.FULL`, `0.33×` on `EffectsQuality.REDUCED`) and scale it up to fill the screen via `placeWithLayer { transformOrigin = TransformOrigin(0f, 0f); scaleX = 1f / scale; scaleY = 1f / scale; compositingStrategy = CompositingStrategy.Offscreen }`.
- **Rationale**: Aurora curtains are soft, atmospheric gradients without sharp edges. Shading `0.5×` width × `0.5×` height reduces fragment shader invocations by 4× (`~9×` at `0.33×`) while bilinear hardware upscaling keeps the result silky smooth.
- **Alternatives considered**: Full-resolution shading with fewer octaves. Rejected as primary path because mobile fill-rate is the main bottleneck on high-DPI (1440p+) displays; kept as mental fallback if any driver exhibits scaling artifacts.

## 3. Compile-Time Shader Tiering

- **Decision**: Parameterize the AGSL source generator `buildAuroraAgsl(octaves: Int, layers: Int)` by `EffectsQuality` (`FULL`: 3 octaves, 3 curtain layers; `REDUCED`: 2 octaves, 2 curtain layers).
- **Rationale**: Baking loop bounds as compile-time constants lets the GPU shader compiler unroll loops and eliminates per-pixel dynamic branching.
- **Alternatives considered**: Passing `uLayers` / `uOctaves` as uniforms with `if (i >= uLayers) break;`. Rejected due to worse register allocation and branch divergence on mobile GPUs.

## 4. Accelerometer Physics (`AuroraDynamics`)

- **Decision**: Implement a pure-Kotlin, allocation-free `AuroraDynamics` class stepped once per vsync (`withFrameNanos`) with clamped `dtSec <= 0.05f`, driven by `TiltGravityTracker` outputs (`rawAccelX/Y`, `gravityAngleRad`, `linearAccelX/Y`):
  1. **Underdamped Spring Parallax** (`ζ ≈ 0.75`, `ω ≈ 7.5 rad/s`): integrates target tilt `(rawAx / 9.8, (rawAy - 9.8) / 9.8)` clamped to `[-1, 1]` with semi-implicit Euler, giving subtle physical overshoot when tilting. Stars shift `0.2×`, far curtain `0.5×`, near curtain `1.0×`.
  2. **Gravity-Aligned Ray Lean**: smooths `gravityAngleRad` across the `±π` boundary (shortest-arc unwrap) and clamps lean to `±0.35 rad` (`~20°`) so rays hang naturally toward physical down without distorting.
  3. **Shake-Triggered Substorm**: when `hypot(linAx, linAy) > 6.0f` m/s² and cooldown (`0.40s`) has elapsed, adds energy (capped at `1.0f`) that decays exponentially (`exp(-dt * 2.2)` → fades over ~1.5s) and drives a horizontal flare wave + clock acceleration. No haptic vibration is triggered.
- **Rationale**: Keeping physics in pure Kotlin makes all invariants (spring settling, wrap-safe angle smoothing, threshold/cooldown/decay) 100% deterministic and JVM unit-testable without Robolectric or hardware sensors.
- **Alternatives considered**: Putting smoothing inside AGSL or `LaunchedEffect` Compose `Animatable`s. AGSL cannot persist state across frames without ping-pong FBOs; `Animatable` per frame causes unnecessary coroutine/snapshot overhead compared to a single `withFrameNanos` loop.

## 5. Quality Tiering, 60 fps Cap & Accessibility Fallback

- **Decision**: Integrate `EffectsQualityController`:
  - `FULL`: `0.5×` scale, 3 octaves × 3 layers, native refresh rate, frame-budget watchdog (`>25ms` EMA sustained for `1.5s` → `reportFrameBudgetExceeded()`).
  - `REDUCED`: `0.33×` scale, 2 octaves × 2 layers, throttled to ~60 fps (`16.6ms` frame interval) on 120 Hz displays.
  - `MINIMAL` (or shader compilation failure): static `Brush.verticalGradient` bands scaled solely by `countdown.progress.floatValue` with zero time-based animation.
- **Rationale**: Mirrors `FluidLiquidOverlay` and satisfies `EffectsQuality` accessibility ("Remove animations") and thermal/battery constraints.
