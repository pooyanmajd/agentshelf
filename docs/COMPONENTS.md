# Reusable mini-app components

Extend the existing host-owned declarative catalog across generation, validation, native rendering, persistence, docs and tests. Preserve all saved mini apps and existing controls. Keep the current visual design.

Support headings, lists, articles with source and date, fixtures, scores, stats, tables, timelines, progress and single-choice input. Support curated news feeds with at least one sports and one general news source. Fetch on demand via HTTPS from host-owned source IDs, with timeouts, bounded parsing, cached items and honest loading, offline and empty states. Never present invented current news or scores as live. Other topics should reuse the same components.

Implement real optional local reminder notifications. Require a user action to schedule, handle Android notification permission and denial, support cancel, isolate reminders per component and open the owning mini app on tap. Use an OS-backed scheduling mechanism and clearly communicate timing. No external code, arbitrary model URLs or mini-app installs. Document supported JSON examples and add regression tests for malformed and legacy payloads.

## Implemented component catalog

The host accepts 17 component wire names. A definition still has `title` and 1 to 6 `screens`, each screen has a `title` and 1 to 12 `components`, and the whole app is limited to 72 components and 64 KB of UTF-8 JSON.

| Type | Required fields | Optional or interactive data |
| --- | --- | --- |
| `heading`, `text`, `progress` | `label` | `progress` stores a 0 to 100 value |
| `counter`, `check`, `note` | `label` | Values are editable and saved per component |
| `list`, `fixtures`, `scores`, `stats`, `timeline` | `label`, `items` | Each item has `title` and optional `detail`, `value`, `status` |
| `article` | `label`, `body`, `source`, `date` | Static editorial content |
| `table` | `label`, `columns`, `rows` | Every row has exactly one cell per column |
| `single-choice` | `label`, `options` | 2 to 12 distinct options, one selection saved |
| `news` | `label`, `sourceId` | `bbc-sport` or `bbc-news`, fetched on demand |
| `reminder` | `label`, `minutes` | 1 to 10080 minutes, scheduled only after a user action |
| `image` | `label`, `sourceId` | A bundled topic photo. `label` is the accessible description |

All unknown fields are rejected. The existing `{"type":"text","label":"..."}` style remains valid, so saved v1 mini apps and their `state.<appId>.<screen>.<component>` values continue to reopen. Values written by the current app use stable control identities under `control.*`. A legacy app keeps positional lookup only while it still has an explicit legacy identity. On its first revision, the host migrates values to control identities, records the initial definition in history if needed, writes the ledger and removes the positional keys in one atomic preferences commit.

### Bundled images

`image.sourceId` is restricted to `stadium`, `botanical`, `newsroom`, `mountains`, `ocean`, `city`, `library`, `kitchen` or `space`. The photos are local app assets, so rendering them needs no network permission. `label` is the accessible description and is also shown to assistive technology.

```json
{"type": "image", "label": "A quiet library reading room", "sourceId": "library"}
```

### Content components

```json
{
  "title": "Match Weekend",
  "screens": [
    {
      "title": "Briefing",
      "components": [
        {"type": "heading", "label": "Saturday"},
        {"type": "text", "label": "Check the lineup before you leave."},
        {
          "type": "article",
          "label": "Derby preview",
          "body": "Two sides meet after a short turnaround.",
          "source": "AgentShelf Desk",
          "date": "2026-12-04"
        },
        {
          "type": "fixtures",
          "label": "Fixtures",
          "items": [
            {"title": "North FC vs South FC", "detail": "League", "value": "15:00", "status": "Scheduled"}
          ]
        },
        {
          "type": "scores",
          "label": "Latest entered score",
          "items": [
            {"title": "North FC", "value": "2"},
            {"title": "South FC", "value": "1"}
          ]
        },
        {
          "type": "stats",
          "label": "Season totals",
          "items": [
            {"title": "Matches", "value": "12"},
            {"title": "Points", "value": "24"}
          ]
        },
        {
          "type": "table",
          "label": "Standings",
          "columns": ["Team", "Points"],
          "rows": [["North FC", "24"], ["South FC", "21"]]
        },
        {
          "type": "timeline",
          "label": "Match day",
          "items": [
            {"title": "Gates open", "value": "13:00"},
            {"title": "Kickoff", "value": "15:00", "status": "Scheduled"}
          ]
        },
        {"type": "progress", "label": "Warm-up complete"},
        {"type": "single-choice", "label": "Travel", "options": ["Train", "Car"]}
      ]
    }
  ]
}
```

`fixtures` and `scores` are authored data. They do not become live scores. Use an honest `status` such as `Scheduled`, `Final` or `Entered manually`. The validator rejects `live` wording in their labels or statuses.

### Curated news

```json
{
  "title": "Briefing Desk",
  "screens": [
    {
      "title": "Headlines",
      "components": [
        {"type": "news", "label": "Sport", "sourceId": "bbc-sport"},
        {"type": "news", "label": "General news", "sourceId": "bbc-news"}
      ]
    }
  ]
}
```

The model can select only those two host-owned source IDs. The app maps each ID to a fixed HTTPS RSS URL, applies connect and read timeouts, rejects documents over 256 KB, keeps at most 20 parsed items, and caches the last successful feed. The UI shows loading, an honest error, an empty state, or clearly labelled saved headlines. It never turns a model-written headline into a live feed.

### Local reminders

```json
{
  "title": "Leave on time",
  "screens": [
    {
      "title": "Match day",
      "components": [
        {"type": "reminder", "label": "Leave for the match", "minutes": 45}
      ]
    }
  ]
}
```

A reminder is inert until the user taps **Schedule reminder**. On Android 13 and later the app requests notification permission and explains a denial. Scheduling uses `AlarmManager`, stores the trigger time under a key containing the app, screen and component indexes, and offers **Cancel**. Delivery is an inexact alarm and can be delayed by OS power management. Tapping the notification opens the owning mini app.

A revision keeps a scheduled reminder only when the same reminder control remains at the same screen and component position. If a reminder is moved, removed or replaced, its old alarm is cancelled. The edit flow does not reschedule it automatically.

### Edit with AI and revision history

Use **Edit with AI** inside a saved mini app to request additions, removals or reorganization. AgentShelf sends the complete current definition and instruction to the configured local Ollama model, validates the reply, and shows a preview before **Apply changes** is available. **Back** discards the preview. A failed, conflicting or discarded edit does not change the saved definition or history.

Applied edits keep the mini app ID. The edit request annotates each existing component with a host origin reference. The model may return that reference only for a component that continues the same previous component, and the host rejects unknown, duplicate, type-changing or otherwise invalid references. Origin metadata is stripped before the declarative definition is saved. Valid origins retain checkbox, counter, note, progress and single-choice values across renames, inserts, moves, removals and reordered duplicate labels. New or ambiguous controls without an origin receive new identities and start empty. **History** shows the stored instructions after a restart. History is read-only and capped at 50 revisions.

### Legacy payload

```json
{
  "title": "Plant Care",
  "screens": [
    {
      "title": "Today",
      "components": [
        {"type": "check", "label": "Water the basil"},
        {"type": "note", "label": "Leaf observations"}
      ]
    }
  ]
}
```
