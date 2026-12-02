# Feature Matrix / Acceptance Checklist

## Core workspace
- [ ] Viewport orbit, pan, zoom, frame selected
- [ ] Object selection and multi-selection
- [ ] Transform gizmos, snapping, local/global axes
- [ ] Outliner: select, hide, lock, rename, group
- [ ] Undo/redo integrated with all edit operations

## Modeling
- [ ] Primitive creation
- [ ] Object/Edit/Vertex/Edge/Face modes
- [ ] Move/rotate/scale/duplicate/delete
- [ ] Extrude/inset/bevel/subdivide/loop cut
- [ ] Mirror/array/solidify/boolean/subdivision
- [ ] Normals and smooth/flat shading

## Sculpting
- [ ] Draw/smooth/grab/inflate/flatten/crease
- [ ] Brush radius/strength/symmetry
- [ ] Remesh and undo

## Materials and UV
- [ ] Material properties: base color/metallic/roughness/opacity
- [ ] SAF image import
- [ ] UV assignment and image texture sampling
- [ ] Texture save/reload and missing-file handling
- [ ] Normal/roughness/metallic/AO maps where renderer supports them

## Animation and characters
- [ ] Timeline, frame range, FPS and playback
- [ ] Transform keyframes and interpolation
- [ ] Camera animation
- [ ] Armature, skin weights, pose controls
- [ ] IK/FK only when actually implemented

## Simulation and rendering
- [ ] Rigid body and collision
- [ ] Particles and simulation cache
- [ ] Cloth/fluid/smoke only with real simulation backend
- [ ] Lighting/shadows/environment
- [ ] Still render and video export to chosen URI

## Reliability
- [ ] GLB/glTF imports visible and selectable
- [ ] Existing projects open and save
- [ ] Existing features pass regression checks
- [ ] No disappearing controls or blank text tool
- [ ] No unexpected particle drift in new scenes
- [ ] Gradle build and GitHub Actions succeed
