# Integration notes

- These are contracts, not drop-in complete implementations.
- Replace `SceneObjectId`/`Transform3D` with existing IN3D scene types where possible.
- Keep all scene mutations on the renderer's required thread.
- Run heavy mesh, texture decode, import and export work off the UI thread.
- Connect Android SAF pickers in the existing activity/navigation layer.
- Persist animation/material data in the existing project serialization format with versioned migrations.
- For command history, ensure commands capture reversible state and do not mutate stale object references.
- Add tests for selection identity, command undo/redo, keyframe ordering, material URI persistence, import visibility and export file existence.
