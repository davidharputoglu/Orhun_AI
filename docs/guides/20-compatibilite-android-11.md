# Guide 20 — Compatibilité Android 11 (et plus)

## Configuration du projet

- `minSdk = 30` (Android 11)
- `targetSdk = 35` (Android 15)
- `compileSdk = 35`
- Kotlin 2.0, Jetpack Compose, Room 2.6, NDK 26.1.10909125, CMake 3.22.1, JDK 17.

## Points de compatibilité Android 11+

- **Stockage** : les exports passent par MediaStore (`Téléchargements/Orhun`) ; pas de permission de stockage globale.
- **Notifications** : la permission `POST_NOTIFICATIONS` est demandée à partir d'Android 13.
- **Alarmes exactes** : `SCHEDULE_EXACT_ALARM` pour les rappels et scénarios (à autoriser dans Android 12+ si demandé).
- **Overlay** : permission « Afficher par-dessus d'autres applications ».
- **Micro en arrière-plan** : service en avant-plan de type `microphone` (wake word).
- **Wi-Fi / Bluetooth / mode avion** : Android 11+ interdit le basculement direct par une application ; Orhun ouvre les panneaux de réglages.
- **Capture d'écran** : via le service d'accessibilité (API 30+) ou le partage d'une capture vers Orhun.

## Vérifier sur ton appareil

1. Installe l'APK debug sur Android 11, 12, 13, 14 ou 15.
2. Ouvre l'application : onboarding, overlay, notes, assistant.
3. Signale tout plantage via Paramètres → Rapport de bug.

**Aucun test n'a été fait sur un appareil réel ni sur émulateur.**
