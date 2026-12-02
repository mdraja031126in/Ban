# IN3D ULTIMATE — Professional Feature Add-on Pack

यह मौजूदा IN3D ऐप में merge करने के लिए अलग integration pack है। यह नया standalone ऐप नहीं है।

## जरूरी सच्चाई
यह pack एक integration starter है: इसमें feature architecture, Kotlin data models/interfaces, feature checklist और merge निर्देश हैं। यह अपने-आप Prisma3D जैसा पूर्ण 3D engine नहीं बन जाता। वास्तविक mesh editing, rendering, rigging, physics आदि को IN3D के मौजूदा rendering engine और project model से जोड़ना होगा।

## Google AI Studio में उपयोग
1. अपने पूरे Android Studio source project को AI Studio में दें।
2. यह ZIP भी अपलोड करें।
3. `docs/AI_STUDIO_MERGE_INSTRUCTIONS.md` को निर्देश के रूप में दें।
4. AI Studio से पहले source project की भाषा, package, engine और architecture जाँचने को कहें।
5. Kotlin files को तभी सीधे merge करे जब project Kotlin हो; अन्यथा इन्हें मौजूदा भाषा में समकक्ष रूप में port करे।
6. हर feature को असली engine operation से जोड़े; placeholder buttons न बनाए।
7. मौजूदा फीचर हटाने/बदलने से पहले regression tests चलाए।

## इस pack में
- feature inventory और implementation roadmap
- Kotlin integration interfaces/data models (starter code)
- selection/command, timeline, material, import/export contracts
- QA acceptance checklist

## Package note
Starter code का package `com.in3d.ultimate.addon` है। इसे project के वास्तविक package के अनुसार बदला जा सकता है।
