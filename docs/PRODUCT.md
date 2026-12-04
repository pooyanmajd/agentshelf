# AgentShelf product brief

AgentShelf turns a subject or idea into a useful mini app inside one Android host. The user types “football match tracker”; the connected AI chooses screens, labels and components from the host catalog. The result opens immediately. A second idea creates a separate mini app on the same shelf.

## User journeys

- Create from a free-form brief, see progress, and retry an actionable failure with the brief preserved. The model must actually generate the definition. A second, unrelated brief should produce a different useful composition.
- Compose named screens from the [component catalog](COMPONENTS.md), including news feeds, editable controls and opt-in local reminders. Support the football example and unrelated subjects using the same renderer. Keep model output declarative and restrict it to known components and actions.
- Reopen a saved mini app offline after killing the host process. Its values and other mini apps’ values stay independent. Read previously saved v1 definitions and values from the preceding prototype.
- Keep interaction simple, accessible and usable on a small phone and a wider display. Use readable labels, sensible defaults, and loading, empty and error states.

## Runtime and delivery

Use Kotlin and Compose with the existing build scaffold and installed SDK. For the development path use the existing local Ollama service, model selection and structured generation. Keep credentials out of the Android client. Mini apps are data rendered in process. Exclude package management, executable downloads, signing, store submissions and external installation flows.

## Acceptance

1. Generate a football tracker and a distinct non-sports app from natural language using the local model.
2. Change a score, a check and a note. Navigate between screens, kill and reopen the host, and verify the values. Confirm independent state across mini apps.
3. Reject malformed or oversized definitions and unsupported components before storing them. Test model unavailability and reopening a saved app offline.
4. Run assembly, lint and focused regression tests. Provide reproducible run instructions and record observed results and limits in docs/VERIFICATION.md.
