# Mini-app studio

Open a saved mini app and tap **Edit**. Describe the change, review the proposed screens and controls, and tap **Apply changes**. **History** shows up to 50 revisions for that app, including the instruction and save time. On the first edit of an older app, AgentShelf also records its starting definition.

An edit runs against the current saved definition. Internal control references let the host keep a value when its field moves or is renamed. Discarding a preview leaves the stored definition alone. Applying an edit cancels scheduled reminders whose component moved or changed. Schedule them again from their new location.

The generator can select an optional top-level `coverSourceId` and place `image` components inside screens. Older apps get a cover based on their title. The nine bundled covers work offline. For an inline image, tap **Generate illustration** to have the selected local Ollama model draw a new vector poster from the subject and image description. The resulting illustration is saved locally. **Restore original** switches back to the photograph. Generating new content requires the development tunnel to Ollama.

The cover assets were made with the built-in image generator as an editorial photography atlas. The subjects were a floodlit football stadium, sunlit greenhouse leaves, a broadcast newsroom, alpine peaks, a turquoise wave, a city at dusk, a walnut library, a citrus kitchen and Saturn. They are packaged individually under `app/src/main/res/drawable-nodpi/studio_*.jpg`.
