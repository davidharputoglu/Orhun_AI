# Guide 22 — Liste des permissions

Source : `app/src/main/AndroidManifest.xml`. Dernière vérification : version 0.6.0 / base v4.

## Permissions Android déclarées

| Permission | Usage |
|---|---|
| `INTERNET` | Modèles, météo, actualités, recherche web (selon le mode internet) |
| `ACCESS_NETWORK_STATE` | Savoir si une connexion existe |
| `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | État Wi-Fi, découverte réseau locale |
| `READ_PHONE_STATE` | État des appels |
| `VIBRATE` | Retour haptique |
| `SYSTEM_ALERT_WINDOW` | Robot flottant (overlay) |
| `FOREGROUND_SERVICE` | Services en avant-plan |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Service overlay |
| `FOREGROUND_SERVICE_MICROPHONE` | Wake word (écoute micro) |
| `RECORD_AUDIO` | Commandes vocales et wake word |
| `READ_CONTACTS` | Recherche de contacts |
| `CALL_PHONE` | Appels |
| `POST_NOTIFICATIONS` | Notifications (Android 13+) |
| `READ_CALENDAR`, `WRITE_CALENDAR` | Agenda et rendez-vous |
| `RECEIVE_BOOT_COMPLETED` | Relance des rappels et scénarios au démarrage |
| `SCHEDULE_EXACT_ALARM` | Rappels et scénarios à heure exacte |
| `READ_MEDIA_IMAGES`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO` | Pièces jointes et médias |
| `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` | Condition « lieu » des scénarios (avec accord) |

## Fonctions déclarées (non obligatoires)

```xml
<uses-feature android:name="android.hardware.touchscreen" android:required="false" />
<uses-feature android:name="android.software.leanback" android:required="false" />
```

## Accès spéciaux demandés dans Android

- **Afficher par-dessus d'autres applications** : robot flottant.
- **Service d'accessibilité** (`.service.OrhunAccessibilityService`) : contrôle des applications tierces, capture d'écran.
- **Accès aux notifications** (`.service.OrhunNotificationListener`) : lecture des notifications, réponses rapides, contrôle média.
- **Clavier** (`.ime.OrhunImeService`) : clavier AI optionnel.

## Composants déclarés

- Activités : `ShortcutActivity`, `RuneActivity`, `NoteShareActivity`, `MainActivity`, `OnboardingActivity`, `HomeActivity`, `VoiceInputActivity`, `BroadcastActivity`, `MediaActivity`.
- Services : `OverlayService`, `WakeWordService`, `OrhunAccessibilityService`, `OrhunNotificationListener`, `OrhunImeService`.
- Récepteurs : widgets (`OrhunWidgetSmall`, `Medium`, `Wide`), `CallReceiver`, `ReminderReceiver`, `ExportReceiver`, `ScenarioReceiver`, `BootReceiver`, `MediaReceiver`.

## Principe

Aucune permission n'est utilisée sans ton accord. Internet et le contrôle d'applications se règlent séparément. En incognito et en profil enfant, ces accès sont bloqués.
