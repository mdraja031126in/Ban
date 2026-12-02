# AI Studio Merge Instructions — IN3D ULTIMATE

आप एक मौजूदा Android ऐप IN3D ULTIMATE को अपडेट कर रहे हैं। यह ZIP केवल add-on starter pack है। इसे मौजूदा ऐप में integrate करें; नया ऐप या अलग launcher app न बनाएँ।

## सबसे पहले audit
- पूरे source repository की फाइलें पढ़ें।
- वास्तविक भाषा (Kotlin/Java/C++ आदि), package/applicationId, Gradle modules, min/target SDK, rendering engine, scene graph, mesh representation, storage और navigation पहचानें।
- इस ZIP के Kotlin starter files को project की वास्तविक भाषा/architecture के अनुसार adapt करें।
- APK या decompiled code को original source न मानें।

## Preservation rules
- सभी मौजूदा working screens, buttons, tools, project formats और settings सुरक्षित रखें।
- मौजूदा renderer/scene graph को reuse करें। दूसरा renderer तभी जोड़ें जब तकनीकी रूप से आवश्यक हो और migration सुरक्षित हो।
- पुराने project files खोलने की backward compatibility रखें।
- package name/applicationId न बदलें।
- पुराने UI को हटाकर खाली नया UI न बनाएं। नए tools को मौजूदा navigation में जोड़ें।
- कोई fake/placeholder control न जोड़ें। हर control का वास्तविक operation होना चाहिए।

## Add-on integration sequence
1. Existing scene/object model में stable object IDs और selection state की जाँच/सुधार।
2. Undo/redo command system को मौजूदा editor operations से जोड़ें।
3. Modeling tools: extrude, inset, bevel, subdivide, loop cut, mirror, array, boolean — केवल उन operations को expose करें जिनका वास्तविक mesh implementation हो।
4. Materials: Android Storage Access Framework से image import; image को UV/image texture के रूप में assign करें, केवल base color न बदलें।
5. Animation: timeline, frame range, keyframe tracks, interpolation और transform animation को मौजूदा scene data में persist करें।
6. Import/export: GLB/glTF import में geometry, transforms, materials और hierarchy जाँचें; unsupported features पर स्पष्ट error दें।
7. Camera/render/export: output URI, progress, cancellation, file verification।
8. Advanced systems को अलग चरणों में जोड़ें: rigging/skin weights, IK/FK, physics, particles, cloth/fluid, sculpting, node editor, HDRI/PBR।
9. प्रत्येक चरण पर tests और regression checks चलाएँ।

## Prisma3D-inspired feature targets (copy नहीं)
- Mobile-first 3D viewport, transform gizmos, outliner, properties panel
- Object/vertex/edge/face editing and mesh operations
- Sculpt brushes and remesh
- Materials, UVs and image textures
- Timeline, keyframes, interpolation and camera animation
- Character armature, skinning and rigging
- Physics, particles and simulation cache
- Lighting, camera and render/export workflows
- GLB/glTF import/export and project save/recovery

Prisma3D का proprietary source, assets, icons या exact UI copy न करें। IN3D की अपनी branding और implementation रखें।

## Required output
- वास्तविक modified source files
- changed-file list
- implemented vs pending feature matrix
- build/test commands और वास्तविक परिणाम
- APK artifact/workflow result यदि उपलब्ध हो
- कोई भी build/test result fabricate न करें
