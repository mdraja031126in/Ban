# IN3D Ultimate — Update V3

## Added: UV Editor
- Added a UV Editor quick action in the existing viewport toolbar for selected mesh objects.
- Added a 0–1 UV tile preview with grid and per-face UV wireframe display.
- Added Box, Planar, Spherical and Cylindrical projection actions using the existing unwrap engine.
- Added Flip U, Flip V, Rotate 90 degrees and Fit UVs into the 0–1 tile operations.
- UV transform operations create an undo snapshot, mark mesh geometry dirty, invalidate mesh caches and refresh the viewport.

## Preserved
- Existing project structure, package name, application identity and previous source files are retained.
- Existing Mesh Check and 3D Measurement additions from the previous source archive are retained.

## Validation
- ZIP archive integrity is checked after packaging.
- Source-level integration was reviewed.
- Android Gradle compilation and device runtime tests were not run because a Gradle executable/wrapper is not available in this environment.

## Limitations
- UV preview displays the current per-vertex UV mapping. It is not yet an interactive island-selection/drag editor.
- Fit UVs maps the entire mesh UV bounds into the 0–1 tile; it is not a collision-aware UV island packer.
