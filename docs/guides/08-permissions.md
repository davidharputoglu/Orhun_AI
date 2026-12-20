# Guide 08 — Permissions

Orhun demande les permissions Android au moment où elles servent. Tout est local.

## Permissions Android (manifeste)

- **Micro** (`RECORD_AUDIO`) : commandes vocales, wake word.
- **Contacts** (`READ_CONTACTS`) : recherche de contacts, envoi de messages/appels.
- **Téléphone** (`CALL_PHONE`, `READ_PHONE_STATE`) : appels et état d'appel.
- **Calendrier** (`READ_CALENDAR`, `WRITE_CALENDAR`) : agenda et rendez-vous.
- **Notifications** (`POST_NOTIFICATIONS`) : réponses aux notifications et alertes.
- **Médias** (`READ_MEDIA_IMAGES`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`) : pièces jointes.
- **Localisation** (`ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`) : condition « lieu » des scénarios (seulement avec ton accord).
- **Internet** (`INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`) : uniquement selon le mode internet choisi.
- **Overlay** (`SYSTEM_ALERT_WINDOW`) : robot flottant.
- **Alarmes et démarrage** (`SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`) : rappels, scénarios, export planifié.
- **Services en avant-plan** (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_MICROPHONE`, `VIBRATE`).

## Accès spéciaux (réglages Android)

- **Afficher par-dessus d'autres applications** : pour le robot.
- **Service d'accessibilité** : pour contrôler les applications tierces (optionnel).
- **Accès aux notifications** : pour lire les notifications et répondre (optionnel).
- **Clavier Orhun** : pour le clavier AI (optionnel).

## Permissions par application tierce

Le système de permissions d'Orhun (différent des permissions Android) demande avant chaque application tierce : **Autoriser / Refuser / Une fois / Demander**. Les applications bancaires sont bloquées par défaut. Le journal des actions est consultable et effaçable (Paramètres → Journal). En incognito, les décisions ne sont pas mémorisées.

## Révoquer

- Révoque une permission Android dans **Réglages Android → Applications → Orhun → Autorisations**.
- Révoque une permission par application dans Orhun (Paramètres → Applications / journal).

**Non testé sur un appareil réel.**
