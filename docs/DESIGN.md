# Android redesign brief

Deliver the full user-facing redesign in Jetpack Compose. Aim for a contemporary luxury editorial aesthetic: quiet ink or espresso, warm ivory, a restrained metal accent, generous spacing, tactile surfaces, a distinctive shelf monogram, crisp type hierarchy and deliberate asymmetry. Bring the concept into the layout and controls, beyond recoloring the existing form. Design for narrow phones, wide layouts, dark mode, enlarged type and system bars. Respect reduced motion, use short transitions, avoid artificial splash delays and distracting perpetual animation.

Build a branded launch splash, an intentional welcome/sign-in screen, an inviting home shelf with usable empty and populated states, a focused Create destination, the generated mini-app reader with its native editable controls, and a dedicated Settings page. Make navigation, back, loading, retries and returning to the shelf coherent. Avoid ornamental labels and repeated descriptions. On devices with a secure lock screen support an actual Android device-credential sign-in path. Offer an explicitly local guest path; label it honestly. Keep sessions and settings coherent after relaunch and let users sign out. This UI-first pass uses local device identity. No cloud identities, fabricated OAuth buttons or passwords.

Settings should let the user change the actual model and appearance and manage their local session. Keep existing saved apps and user values compatible. Use existing resources and dependencies wherever possible. Maintain one Android host, live prompt-to-mini-app generation, native catalog components and offline use. Preserve or add focused tests for session/navigation preferences and critical regressions. Update documentation and report which host/emulator checks need independent verification.

## Editorial image

The [shelf still life](../app/src/main/res/drawable-nodpi/shelf_folios.jpg) was generated with the built-in image generator for the welcome and shelf screens. Production prompt:

> Create a wide 2:1 luxury editorial still-life photograph for an Android app called AgentShelf. Three small architectural folios of bone-white cotton paper, deep oxblood leather, and espresso bookcloth resting at slanted angles in a sculptural vintage brushed bronze shelf on a deep espresso studio backdrop. Directional slant of soft late-afternoon light and long shadows. Crop close, emphasize tactile craftsmanship, sophisticated minimalist product photography, rich color and contrast. No typography or visible letters, logos or watermarks. Composition must read at a small size.
