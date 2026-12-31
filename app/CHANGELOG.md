# Changelog

## [0.1.0](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.9...nightjar-v0.1.0) (2026-12-31)


### Features

* **data:** add kid-proofing preferences and PinnedShield timer state ([4f1477d](https://github.com/JoestarLabs/nightjar/commit/4f1477d8727aa5c7ebfa74888d6e379f7f28722a))
* **i18n:** add multi-language support and harden localization architecture ([75def1d](https://github.com/JoestarLabs/nightjar/commit/75def1d173901b346eb318b58c477a926f09f2b3))
* **pinning:** add pinned-app overlay shield and optional Shizuku auto-unpin ([ef5e6b1](https://github.com/JoestarLabs/nightjar/commit/ef5e6b1d40c7aba29611b5b4b102935d2c9d305a))
* **security:** add device-credential-only authenticator for commitment mode ([e2eb6cb](https://github.com/JoestarLabs/nightjar/commit/e2eb6cbf5fc758af3f59532173eb857e4b1ccc28))
* **ui:** wire PIN-gated emergency unlock, pinned-app settings, and diagnostics ([804ef78](https://github.com/JoestarLabs/nightjar/commit/804ef787403a822e4c2f6a7ca3b0439dab9a0fea))


### Bug Fixes

* **audio:** capture chime generation before audio-profile checks ([fd02942](https://github.com/JoestarLabs/nightjar/commit/fd02942e69eb104b1ec67597eff3ec935ec534a4))
* **audio:** play sunset chime via generation-guarded MediaPlayer without VIBRATE permission ([8558e33](https://github.com/JoestarLabs/nightjar/commit/8558e33c25ac06de8b113bba4ae51378df607bec))
* **audio:** resolve actual ringtone URI and release ringtone on timer lifecycle cleanup ([dc0b789](https://github.com/JoestarLabs/nightjar/commit/dc0b789df6d073e13b30799898aae279cca5c255))
* **boot:** sample clock after preference restore retries ([179316d](https://github.com/JoestarLabs/nightjar/commit/179316de40d1dfb24e33e87d4e6c35fce47eb403))
* **data:** bind persisted active policy to start timestamp and retry preference reads after I/O errors ([3339ca4](https://github.com/JoestarLabs/nightjar/commit/3339ca46f31898dcc89ca7af623a2689f7abfd08))
* **data:** retry one-shot restore reads and preserve idle state across read-error retries ([1a03dc8](https://github.com/JoestarLabs/nightjar/commit/1a03dc897cf06692f6bbf5b5f0ed55c10549d522))
* **i18n:** fix RTL slider thumb offset, reserve arrow width, and align localization docs ([6645eea](https://github.com/JoestarLabs/nightjar/commit/6645eeabe0500752ea0579c1fce5d26da9c14250))
* **notification:** align chronometer ceiling offset and smooth short-timer progress updates ([59ef6a9](https://github.com/JoestarLabs/nightjar/commit/59ef6a9d8f8126ebb3d9e49dde8979ef01cc8c65))
* **overlay:** harden Compose overlay lifecycle and add VSync stall recovery ([#78](https://github.com/JoestarLabs/nightjar/issues/78)) ([#84](https://github.com/JoestarLabs/nightjar/issues/84)) ([b6e185a](https://github.com/JoestarLabs/nightjar/commit/b6e185acc60bcae50816885327ab76642f9e6be4))
* **pinning:** fail closed when pinned-app preference read fails on expiry ([ecb1810](https://github.com/JoestarLabs/nightjar/commit/ecb1810a5a79b64e1185611afac98e1f7185be8c))
* **pinning:** guard lock on Main and detect successor pins after auto-unpin ([3e75a51](https://github.com/JoestarLabs/nightjar/commit/3e75a51f516488b1a1a8561e90dc2ef0052996cf))
* **pinning:** harden expiry job lifecycle, shield attachment, and lock-failure recovery ([c68311e](https://github.com/JoestarLabs/nightjar/commit/c68311eede856017a934e771451c1be9a495c3e1))
* **pinning:** keep unpin watcher active if device is re-pinned during settle window ([e832e09](https://github.com/JoestarLabs/nightjar/commit/e832e098faf2c3564e097aa4bb1e95e3b7bbd31b))
* **pinning:** propagate cancellation, retain shield on lock/attach failures, and retry on wake ([56c353a](https://github.com/JoestarLabs/nightjar/commit/56c353aea65367eb51f17b5fe3e3e420d3869bbf))
* **pinning:** serialize watcher launch on main and preserve lock-failure alert on shield recovery ([1605497](https://github.com/JoestarLabs/nightjar/commit/160549716f59a23b6c3a0ea1f1ec083613c5cb75))
* **pinning:** use dedicated notification IDs for lock-failed and shield-unavailable alerts ([4e067d2](https://github.com/JoestarLabs/nightjar/commit/4e067d2dfb87d8934e374a7529bd9d5928dff285))
* **security:** fail closed on timer start read error and use real-time timeout in rehydration test ([7905f27](https://github.com/JoestarLabs/nightjar/commit/7905f2764f98117abc8734ba677b9d6127844901))
* **security:** fail closed on unresolved PIN policy and preserve shield on expiry read error ([6b9f896](https://github.com/JoestarLabs/nightjar/commit/6b9f896765e001b15add54b88f9f92dc3cd3aa75))
* **security:** persist active run stop policy and enforce it on restored orphan stops ([014a1bb](https://github.com/JoestarLabs/nightjar/commit/014a1bbcfb2b82e9c8d379ac012e9329b1bc2164))
* **security:** publish latched run commitment and PIN policy on TimerState.Running ([43bacf8](https://github.com/JoestarLabs/nightjar/commit/43bacf8d34d6b5f26ee9c93cdeb61ad7d4474995))
* **service:** scope ACTION_STOP to active running countdown and reject post-expiry stops ([b0db666](https://github.com/JoestarLabs/nightjar/commit/b0db6668438205ef4ca2ee094381e7a97781e528))
* **service:** use atomic stop gate, serialize Running ticks, and allow stopping restored timers ([3dd86ad](https://github.com/JoestarLabs/nightjar/commit/3dd86ade05f9b4797e93fdd4359f10882b47acb6))
* **shizuku:** disable UserService debuggable flag and increase cold-start bind timeout ([b53e4bd](https://github.com/JoestarLabs/nightjar/commit/b53e4bd0f977ab85975e2b22f3a6d59e5a78f8a3))
* **ui:** disable LockButton during PinnedShield, require overlay fallback, and clarify strings ([a52da65](https://github.com/JoestarLabs/nightjar/commit/a52da659fb3b2d4580e30e00951749455f0c57f3))
* **ui:** reject stale credential callbacks after timer expiry or replacement ([e2c510d](https://github.com/JoestarLabs/nightjar/commit/e2c510dc9b8906b321f2452cde6fbc1b15767259))

## [0.0.9](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.8...nightjar-v0.0.9) (2026-12-08)


### Miscellaneous Chores

* **release:** trigger 0.0.9 release ([a29211e](https://github.com/JoestarLabs/nightjar/commit/a29211edef6d74b60c373c5d8a94d88ca5ec8d8e))
* **release:** trigger 0.0.9 release ([7ce53f7](https://github.com/JoestarLabs/nightjar/commit/7ce53f76dd403bccfbfaa67590627e34460474be))

## [0.0.8](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.7...nightjar-v0.0.8) (2026-12-08)


### Features

* **aurora:** add AGSL shader, accelerometer dynamics, and AuroraOverlay ([c109ff8](https://github.com/JoestarLabs/nightjar/commit/c109ff8ea48393700b2c7bfea8d8306e03e065fd))
* **aurora:** refine 4-stage real-aurora reveal, traveling pulses, wind drift, and corona ([a6732c8](https://github.com/JoestarLabs/nightjar/commit/a6732c864d2076a32f0b3990850a38665a212480))
* **data:** add AURORA sunset animation preference and strings ([7c5622b](https://github.com/JoestarLabs/nightjar/commit/7c5622bca3ccb7e511b5acd5002d6ff2cbc193ae))
* **dial:** animate start fill and wave-in with context-aware exits ([4b50d5c](https://github.com/JoestarLabs/nightjar/commit/4b50d5c94c6d9d2b4da4419afb9aa78b33f0d6f5))
* **haptics:** add native haptic event layer and wire interactions ([98cb6f0](https://github.com/JoestarLabs/nightjar/commit/98cb6f05bf108ec33901aa1a399e1dd2f8d799f1))
* **overlay:** add haptic cue when sunset warning appears ([d07d890](https://github.com/JoestarLabs/nightjar/commit/d07d890a1abdd6ae538e1e6f6e111693300c39e3))
* **title:** add native press, hold, and stretch haptics to AnimatedAppTitle ([750bc61](https://github.com/JoestarLabs/nightjar/commit/750bc616f3dce0915acae009293ba79a0fd14384))
* **ui:** add locked button shake and smooth color morph on LockButton ([724e04a](https://github.com/JoestarLabs/nightjar/commit/724e04a78d541eb38aefa88606c9964ab1af2acb))
* **ui:** wire Aurora animation into overlay manager, settings, and preview ([0f0e9c7](https://github.com/JoestarLabs/nightjar/commit/0f0e9c7666f2d208d2f58fa66849eac59b6c3059))


### Bug Fixes

* address CodeRabbit review findings on dial lifecycle, detents, and picker haptics ([1a53caa](https://github.com/JoestarLabs/nightjar/commit/1a53caa042b1ba29d403df9bf9979a97a13407cf))
* **aurora:** avoid pow() on negative base in substorm flare ([f399ce9](https://github.com/JoestarLabs/nightjar/commit/f399ce9aab95fe09f29d114287b55a8fddd84763))
* **aurora:** front-load reveal curves for faster ignition on short sunset timers ([a8e2d05](https://github.com/JoestarLabs/nightjar/commit/a8e2d05687130e2fffcf7e4f88ee3e36b5c85abb))
* **aurora:** remove artificial polar vortex and rely on converging overhead curtains ([61688d5](https://github.com/JoestarLabs/nightjar/commit/61688d5b4649d89d9b3e776589ce20807e63afd9))
* **aurora:** replace lattice value-noise with grid-free trig waves to eliminate seam artifacts ([55eb4b0](https://github.com/JoestarLabs/nightjar/commit/55eb4b02f3138eff6e069279b8219e982b996141))
* **dial:** align ZenTimerDial remaining seconds with ceiling rounding used by overlay and service ([b632397](https://github.com/JoestarLabs/nightjar/commit/b6323978a27547e95db9f9960464eeed53c4d0f0))
* **dial:** restore expressive spring bounce in commitment mode and finish regrow ([c625f32](https://github.com/JoestarLabs/nightjar/commit/c625f329ce41c9fba29cdcfe7855ffa47c1b404e))
* **sensor:** seed TiltGravityTracker on first sample in LockTimerService ([4929fde](https://github.com/JoestarLabs/nightjar/commit/4929fde6a276354ac3e1e601418293a646c8ac60))
* **sensor:** seed TiltGravityTracker on first sample in preview dialog ([ee6286f](https://github.com/JoestarLabs/nightjar/commit/ee6286fea009c17549ee54fe4465fe598d33c46d))
* **title:** emit TitleStretchLimit when dragging directly to opposite bound ([f36f545](https://github.com/JoestarLabs/nightjar/commit/f36f545c93f481d4b7529ca4f9e3c98b483d18b2))

## [0.0.7](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.6...nightjar-v0.0.7) (2026-11-24)


### Features

* **overlay:** add 1D wave physics, AGSL caustics, and flow-coupled bubbles to FluidLiquidOverlay ([16a80ce](https://github.com/JoestarLabs/nightjar/commit/16a80ce77f00398e0171bbf7c91ca800c0e4d51c))
* **overlay:** replace 1D wave line with 2D particle fluid and translucent AGSL metaball shader ([8e1dc17](https://github.com/JoestarLabs/nightjar/commit/8e1dc17f94d0354c4ffc8d88f10aab2044cbc986))
* **settings:** add copy debug info option in About section ([e1e22cc](https://github.com/JoestarLabs/nightjar/commit/e1e22cc54b5b51a0ec83cceffbc4b0ab7cac3341)), closes [#51](https://github.com/JoestarLabs/nightjar/issues/51)
* **ui:** add adaptive EffectsQuality policy for power, thermal, and accessibility signals ([1e41d8e](https://github.com/JoestarLabs/nightjar/commit/1e41d8e2f0fb93fdfec9ec4c22e08625b533b15e))


### Bug Fixes

* address code review findings across timer lifecycle, effects quality, and fluid simulation ([223c928](https://github.com/JoestarLabs/nightjar/commit/223c92808e50c9582969b5d0fee4c622cde8811f))
* **build,theme:** align Java 17 target, BuildConfig versionName, windowBackground, and single 1-min notify ([029e686](https://github.com/JoestarLabs/nightjar/commit/029e686169b0322a8f0d0cba427a9db16479278a))
* **notification:** throttle Live Update posts and set accent color ([b99d3b8](https://github.com/JoestarLabs/nightjar/commit/b99d3b8b4213a3c63802b168d0ae7efb5d5b629d)), closes [#52](https://github.com/JoestarLabs/nightjar/issues/52)
* **overlay:** calibrate full-screen liquid fill, lighten water feel, remove bubbles and caustic lines ([8c87f8d](https://github.com/JoestarLabs/nightjar/commit/8c87f8d525fae49ec0205a3ef1688a70d9feaa11))
* **overlay:** compensate accelerometer for display rotation in landscape ([3985a5f](https://github.com/JoestarLabs/nightjar/commit/3985a5fadad43d0179c641329f479a5dcd6dc94b)), closes [#53](https://github.com/JoestarLabs/nightjar/issues/53)
* **overlay:** fix Float32 epoch precision loss, slosh density scaling, and zero-width guards ([3811233](https://github.com/JoestarLabs/nightjar/commit/3811233e9bb88c8305563f351004d89dbc355f6a))
* **overlay:** slightly reduce liquid transparency and refine droplet size ([6192966](https://github.com/JoestarLabs/nightjar/commit/61929660df246bcf8549dfa900b8f4b4bb754f32))
* **service,boot,data:** harden lifecycle, race conditions, and DataStore resilience ([8f80b27](https://github.com/JoestarLabs/nightjar/commit/8f80b277ca3096b1c324299433528a54a5812f55))
* **service:** align countdown tick phase and clamp notification progress ([17b83a0](https://github.com/JoestarLabs/nightjar/commit/17b83a0b5f037fc407c91ec232b8c2b225c0d1e9))
* **timer:** guard expired-timer cleanup by start time and handle service shutdown IO errors ([b4f9334](https://github.com/JoestarLabs/nightjar/commit/b4f93343e6bcd4cf53e16ee6df41447d0973204d))
* **ui,tests:** localize DurationPickerSheet, fix gesture/permission bugs, and repair androidTest build ([731aa5f](https://github.com/JoestarLabs/nightjar/commit/731aa5fdfdcee1f47551cefdbfcb65ae374346ff))
* **ui:** scale liquid bubbles in dp, fix settings dropdown row layout, and configure sheet enabledValues ([3266f12](https://github.com/JoestarLabs/nightjar/commit/3266f12a5692b5b8db9365db2cb2c9c4f1fb7fa0))


### Performance Improvements

* eliminate idle animations, frame allocations, and deprecated Compose APIs ([b8de849](https://github.com/JoestarLabs/nightjar/commit/b8de8499f80ae22906dfc52d0fff13a1cde1101f))

## [0.0.6](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.5...nightjar-v0.0.6) (2026-11-11)


### Features

* **overlay:** add multi-style sunset warning animations ([ecf9f01](https://github.com/JoestarLabs/nightjar/commit/ecf9f017f6db667bc3e6bc3e0030282d56302d9a))
* **overlay:** include all 35 MaterialShapes and eliminate overlapping ([6ff08a9](https://github.com/JoestarLabs/nightjar/commit/6ff08a9bb1a64db3303fcc533a749e3bfe636c32))
* **overlay:** integrate Material 3 Expressive motionScheme and calibrate 0.5s lock buffer ([7a3553a](https://github.com/JoestarLabs/nightjar/commit/7a3553a63cd9a6206243984cc105e08e9cc9e89f))
* **overlay:** tighten MaterialShapes spacing and add Phase 4 blur/frost to plan ([562254a](https://github.com/JoestarLabs/nightjar/commit/562254ae194a3a4a3e1ab2168d22792f7c1b904a))
* **settings:** add live fullscreen preview and clarify sunset warning animation setting ([2685c46](https://github.com/JoestarLabs/nightjar/commit/2685c46888b960d89e29e96490c289358114ea3e))
* **ui:** add liquid ripple effect on timer start ([e99a389](https://github.com/JoestarLabs/nightjar/commit/e99a3899e2a7518939a81bed532a104360e463c4))
* **ui:** add Morphe-inspired reverse circular wavy progress countdown indicator ([07346ec](https://github.com/JoestarLabs/nightjar/commit/07346ec029a87b9c4a8c80fa28759754fcd60b14))
* **ui:** invert wavy progress ripple motion to flow clockwise ([2eb676d](https://github.com/JoestarLabs/nightjar/commit/2eb676d1c263a08c616bede0d33663bab90a3c88))
* **ui:** update timer font to M3 expressive condensed with dynamic crescendo ([37cf56f](https://github.com/JoestarLabs/nightjar/commit/37cf56f6c49481eedb0393b5eace275b70055ff4))


### Bug Fixes

* **overlay:** correct fluid tilt orientation and use native MaterialShapes ([4a3c93c](https://github.com/JoestarLabs/nightjar/commit/4a3c93cfd393f69339ade767e88dcfbaab7d2fcf))
* **overlay:** unify MaterialShapes falling physics and impact landing ([05a8f01](https://github.com/JoestarLabs/nightjar/commit/05a8f01877163b53461b0af210876ec2637e4d84))
* **ui:** address code review findings across timer text, sunset settings, and wavy progress ([5a30b25](https://github.com/JoestarLabs/nightjar/commit/5a30b253f9b70db903087edd5bba1cdf6146dfda))
* **ui:** apply direct sp scaling and separate preview state from persisted sunset animation ([5783079](https://github.com/JoestarLabs/nightjar/commit/5783079b0603761bfa0982d3ae545f2cf892b65f))
* **ui:** persist preview state across recreation and derive drag center from measured pointer bounds ([571a9d4](https://github.com/JoestarLabs/nightjar/commit/571a9d46fcf8c8c7bcaf6a59aa9022a1a5ad8825))
* **ui:** reorder dialogs, capture updated drag callback, and add UI recreation tests ([20dc274](https://github.com/JoestarLabs/nightjar/commit/20dc274969addc23ed2cbeca00e2897060b97ec9))
* **ui:** use full native amplitude to ensure persistent wavy progress indicator ([6d8f2b1](https://github.com/JoestarLabs/nightjar/commit/6d8f2b1ae318bec605aa620809459652c56ee967))


### Documentation

* remove unbuilt blur planning and achieve 100% docstring coverage ([cff532b](https://github.com/JoestarLabs/nightjar/commit/cff532b794867190aa8895ffafa438351beae6fd))


### Tests

* **ui:** verify onSecondsChanged callback replacement during active drag gesture ([b35ffc5](https://github.com/JoestarLabs/nightjar/commit/b35ffc5af8c20f1bc8699de78ec1d36d04bdce80))
* **viewmodel:** add test for setSunsetAnimation ([3fc985f](https://github.com/JoestarLabs/nightjar/commit/3fc985f21f4588ee4aaf090dc8743569fbb078cc))

## [0.0.5](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.4...nightjar-v0.0.5) (2026-11-08)


### Features

* add GitHub repository link to settings screen and update about section strings ([d24d4fa](https://github.com/JoestarLabs/nightjar/commit/d24d4fa79be01304984eea55bd5b79699111499d))
* implement emergency unlock slider to allow overriding commitment mode ([f80e64b](https://github.com/JoestarLabs/nightjar/commit/f80e64be38a8afb9a232405d3c7bcb21864cd168))
* **notification:** display error icon in status bar chip during final minute ([a2ef3e6](https://github.com/JoestarLabs/nightjar/commit/a2ef3e643d5c7e05104757c12c22433ec28dcd0f))
* **notification:** make live update chip turn amber persistently at 1-minute mark ([ab2bf2d](https://github.com/JoestarLabs/nightjar/commit/ab2bf2d0046eafbe0ff5cb273d1d5ed7789144fd))
* **sunset:** add audible chime warning on sunset transition ([a979457](https://github.com/JoestarLabs/nightjar/commit/a9794579791012f9c2b74ae4c067832747c8ff13))


### Bug Fixes

* derive versionCode from versionName instead of using Unix timestamp ([#30](https://github.com/JoestarLabs/nightjar/issues/30)) ([b5ab9dc](https://github.com/JoestarLabs/nightjar/commit/b5ab9dc333ebb869ff35dfed89fde015f0d159ad))
* **security:** preserve commitment mode across device reboots and updates ([12872ec](https://github.com/JoestarLabs/nightjar/commit/12872ec79a8bfb1b06416df5360d0d157dfa068d))
* **security:** preserve commitment mode across device reboots in BootReceiver ([1a41d9b](https://github.com/JoestarLabs/nightjar/commit/1a41d9b0a71e1dc93e96572f219cca2b55b3987b))
* **ui:** expand tap target for setting toggle rows ([63b03bc](https://github.com/JoestarLabs/nightjar/commit/63b03bcc6f8704d557c5ee9a3feefec8107c0413))
* **ui:** pass frequency parameter to yAtX in RisingWaveOverlay ([821e10b](https://github.com/JoestarLabs/nightjar/commit/821e10b102b7e10afec041ad6ccbb497cfca2951))
* **ui:** synchronize switch thumb press animation with row interaction source ([7f02ccc](https://github.com/JoestarLabs/nightjar/commit/7f02ccc4de99051bd712a18a29fcdd650cd9970e))


### Performance Improvements

* optimize wave animation path generation with cubic Bézier curves ([4c5ae79](https://github.com/JoestarLabs/nightjar/commit/4c5ae79579bdf21c918068daf4c851684ccba0dd))
* replace wave lineTo loop with cubic Bézier path builder in RisingWaveOverlay ([853b603](https://github.com/JoestarLabs/nightjar/commit/853b603dfa8b509df2342114c7eec94dc4a7e069))


### Documentation

* document calculateVersionCode in build.gradle.kts ([6f89b5b](https://github.com/JoestarLabs/nightjar/commit/6f89b5bb12bfd2356e3cfbc7f64a31676e362326))

## [0.0.4](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.3...nightjar-v0.0.4) (2026-07-29)


### Features

* integrate AboutLibraries for license management and add a dedicated dependencies screen to settings ([922c6f6](https://github.com/JoestarLabs/nightjar/commit/922c6f6beb440a63e2c90711c24c7367a4b72adc))
* **settings:** open system per-app language settings on Android 13+ ([e82133a](https://github.com/JoestarLabs/nightjar/commit/e82133adc0a7ac1decf0c4399f0124bce4d24978))


### Bug Fixes

* **timer:** synchronize timer displays and fix countdown drift ([d4fb001](https://github.com/JoestarLabs/nightjar/commit/d4fb001300c40b2da2425827e71adbaf1b402332))
* **ui:** improve text and UI scaling for accessibility ([a3a54bd](https://github.com/JoestarLabs/nightjar/commit/a3a54bd841c0bd7bd50403da5ee5661f609bfa22))
* **ui:** restore getValue imports required by Kotlin property delegates ([0b1e8cd](https://github.com/JoestarLabs/nightjar/commit/0b1e8cd32dafb79121c3f2a2404fdd78b57e9a1b))


### Performance Improvements

* **ui:** precompute tick mark radians in ZenTimerDial and clean up unused imports ([10f3817](https://github.com/JoestarLabs/nightjar/commit/10f3817307d0707df98e01e1bcebc0e0494b8fad))

## [0.0.3](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.2...nightjar-v0.0.3) (2026-06-24)


### Features

* add more interactive touch animations and input constraints to AnimatedAppTitle ([a7734ff](https://github.com/JoestarLabs/nightjar/commit/a7734ffd5a12c4e3c8f9989f8d146ae6d1f05c5a))


### Performance Improvements

* cache notification lock icon bitmap and hoist tick mark angles list ([b93d0b4](https://github.com/JoestarLabs/nightjar/commit/b93d0b4f2c56695fe7d38e0e15ed782ebf633133))


### Miscellaneous Chores

* refactor code and XML formatting for improved readability ([ed9655f](https://github.com/JoestarLabs/nightjar/commit/ed9655f7db80207147f37fb7a18b33f6116fd04c))

## [0.0.2](https://github.com/JoestarLabs/nightjar/compare/nightjar-v0.0.1...nightjar-v0.0.2) (2026-06-13)

### Features

* add commitment mode to prevent timer cancellation and implement a one-minute remaining
  notification
  alert ([14f70f7](https://github.com/JoestarLabs/nightjar/commit/14f70f753d0a71a86ac9bac7158cd6ad5afe0e16))
* add custom duration picker sheet and integrate into home screen for timer
  adjustment ([4915f68](https://github.com/JoestarLabs/nightjar/commit/4915f6804e739759c07183284aa8b5b04dd89021))
* add dynamic shape morphing to LockButton, scale-offset effects to PresetChips, and breathing
  animation to
  StatusChip ([bbee1d1](https://github.com/JoestarLabs/nightjar/commit/bbee1d17e93c4152c1b6cca0a89b37763824a194))
* add lifecycle-based refresh trigger to update permission statuses on screen resume and improve UI
  descriptions ([b97dece](https://github.com/JoestarLabs/nightjar/commit/b97decedd62d5d438e3ed7f11d39d4b4c4a697e2))
* apply tint to lock notification icon in
  LockTimerService ([2f2dc3e](https://github.com/JoestarLabs/nightjar/commit/2f2dc3e1fca7c44acaa10493c09bab404a47b030))
* encapsulate app title variable font animation into a reusable AnimatedAppTitle
  component ([10f6f63](https://github.com/JoestarLabs/nightjar/commit/10f6f6317a433725fcc9b7a38257513a58a16aad))
* implement animated squiggly dial arc and configurable timer presets in
  settings ([27e837d](https://github.com/JoestarLabs/nightjar/commit/27e837df3b65613e06144f6c8a79099da07de898))
* implement enhanced timer progress notification with Android 16+ ProgressStyle
  support ([84db38e](https://github.com/JoestarLabs/nightjar/commit/84db38e63117db2f7a37de154842b6deadba3708))
* implement sunset mode with custom rising wave overlay and permission
  management ([49c6772](https://github.com/JoestarLabs/nightjar/commit/49c67728c2f8ce77a7eb97e5be3be5b33d6325dc))
* implement variable font animations for TimerText and tactile physics for ZenTimerDial
  interaction ([326f17f](https://github.com/JoestarLabs/nightjar/commit/326f17f3cac32d0a25506be125a060d0b0bb0610))
* replace Jetpack Navigation with activity-based navigation for
  settings ([ad3d1bf](https://github.com/JoestarLabs/nightjar/commit/ad3d1bf7b40c476b9d4d2872651251e2f119a8a9))
* replace system fonts with Google Sans Flex variable font and implement animated title typography
  on Home
  screen. ([d9ab371](https://github.com/JoestarLabs/nightjar/commit/d9ab37102fefe8e856e4117342ba2c40c5b3b6c7))
* update app icon foreground and
  background ([8f79331](https://github.com/JoestarLabs/nightjar/commit/8f7933194d8f5c446298f953873c6a643a76ad66))
* update ZenTimerDial animation to use linear tweening during active
  countdowns ([2ab9fa3](https://github.com/JoestarLabs/nightjar/commit/2ab9fa380c9a158373feebb494edb2bf8c95e87a))
* upgrade SettingsScreen to use MediumFlexibleTopAppBar with descriptive
  subtitle ([e8cce72](https://github.com/JoestarLabs/nightjar/commit/e8cce721215bc7712ae9a7c62d7b1d3d04a6dbf6))

### Bug Fixes

* trigger release
  0.0.2 ([5d6f8dc](https://github.com/JoestarLabs/nightjar/commit/5d6f8dc091cdbdb8b8000bff675c872493048b05))
