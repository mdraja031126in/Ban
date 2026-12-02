# IN3D Ultimate — incremental source update

This package is based on the user's existing `in3d (1)(1).zip` Android Studio project. It is not a new application.

## Included updates

### 1. Mesh Check
- Vertex, edge and face counts
- Boundary and non-manifold edge screening
- Degenerate and invalid face screening
- Loose vertex and coincident-position counts
- Bounding dimensions
- Clearly labels the result as a preliminary topology check, not a printability guarantee

### 2. 3D Measurements
- Added a `Measure` action beside the existing AI Studio and Mesh Check actions in the viewport
- Reports local-space bounding dimensions and centroid
- Reports triangulated surface area
- Reports enclosed volume only when the mesh passes a basic closed-edge and face-validity screen
- Supports m, cm and mm display units
- Includes a note that scene scale must be configured for real-world dimensions

## Preservation
- Uses the existing application ID, Gradle setup, Kotlin/Compose architecture, resources, and source project.
- Existing project files and assets from the original ZIP are retained.
- No existing modeling feature was intentionally removed.

## Verification status
- Source-level integration and ZIP contents checked.
- A Gradle wrapper is not included in the supplied source archive and Gradle is not installed in this execution environment; therefore an APK build and runtime test were not performed.
- Run a Gradle sync and `assembleDebug` in Android Studio / the intended build environment before installing.
