# Orhun AI 📱

![Orhun](logo_runes.png)

[English](#english) | [Français](#français) | [Türkçe](#türkçe)

---

## English

**Intelligent, private, multi-device AI personal assistant.**

Orhun AI is an Android assistant designed to operate primarily offline, ensuring maximum privacy while providing advanced artificial intelligence features. It is specifically optimized for Turkic language support and uses an innovative floating overlay interface.

### ✨ Key Features

- **Offline AI**: Runs a free local language model (verified list: Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, all Apache-2.0, GGUF format) with llama.cpp. The model is downloaded once from Hugging Face and then works without internet.
- **Device-aware model choice**: The Assistant tab reads the device RAM, free storage, CPU cores and processor type. It marks which model is recommended for that device, shows models that are too heavy (not enough RAM or storage) and disables their download. An optional Hugging Face search finds other free GGUF models (known free licenses only) that fit the device.
- **Offline Voice**: Speech recognition with Vosk small models (French, English, Turkish; Apache-2.0, about 40 MB each), downloaded once. Falls back to the Android recognizer if no Vosk model is installed.
- **Local Commands**: "open YouTube", "volume up/down", "play", "pause", "next", "back", "home", "recent apps" (FR/EN/TR).
- **Turkic Support**: Interface in French, English and Turkish, Orkhon rune logo, phonetic contact search adapted to Turkic languages.
- **Floating Overlay Interface**: Quick access via a draggable interactive robot.
- **Writing & Documents**: Templates and export of letters, emails, and reports in 9 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
- **Contact Management**: Intelligent phonetic search, call / SMS / WhatsApp with confirmation, learned corrections.
- **Notes**: Create, search, pin, archive, trash (30 days), tags, export.
- **Multi-Device**: Basic local sync protocol with a shared token (not yet tested on two devices).

### 🛡️ Privacy & Ethics

- **Zero Cloud by default**: Your data, contacts, conversations and voice stay on your device.
- **Open Source**: Licensed under GPL-3.0. No proprietary dependencies (no Google Play Services, no ML Kit).
- **Free**: No ads, no in-app purchases, no premium version.

### 🚧 Project Status

- Phase 1 (base: overlay, onboarding, settings) – done.
- Phase 2 (notes, contacts, writing, export) – done.
- Phase 3 (offline AI, offline voice) – done. Native libraries are built for `arm64-v8a`, `armeabi-v7a` and `x86_64`.
- Phase 4 (app control, multi-device, handwriting, voice) – done, with one limit:
  - App control: volume works directly; "open app" uses Android intents; media play/pause/next/previous and back/home/recents need the accessibility service and notification access, enabled by the user in Android settings.
  - Multi-device sync: TCP + NSD server and signed messages (`ORHUN1|token|command|data`). Pairing is done in Settings: enter the same token on both devices, then enable sync. No automatic device discovery screen yet; not yet tested on two devices.
  - Handwriting: offline recognition of one character at a time (digits 0-9 and uppercase letters A-Z) with a built-in template matcher; a handwriting pad is in the Assistant tab.
  - Voice output: reads answers with the Android system voice; speed and pitch can be changed in Settings. **Voice cloning is not available** (no free, lightweight offline cloning engine is integrated).
- Not yet tested on a physical Android device.

---

## Français

**Assistant personnel AI intelligent, privé et multi-appareil.**

Orhun AI est un assistant Android conçu pour fonctionner prioritairement hors ligne, garantissant une confidentialité maximale tout en offrant des fonctionnalités avancées d'intelligence artificielle. Il est particulièrement optimisé pour le support des langues turciques et utilise une interface innovante sous forme d'overlay flottant.

### ✨ Fonctionnalités Principales

- **IA hors ligne** : utilise un modèle de langage libre local (liste vérifiée : Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, tous en licence Apache-2.0, format GGUF) avec llama.cpp. Le modèle est téléchargé une fois depuis Hugging Face, puis fonctionne sans internet.
- **Choix des modèles selon l'appareil** : l'onglet Assistant lit la RAM, le stockage libre, le nombre de cœurs et le type de processeur de l'appareil. Il indique le modèle recommandé pour cet appareil, signale les modèles trop lourds (RAM ou stockage insuffisants) et désactive leur téléchargement. Une recherche Hugging Face optionnelle trouve d'autres modèles GGUF libres (licences libres connues uniquement) qui tiennent sur l'appareil.
- **Voix hors ligne** : reconnaissance vocale avec les petits modèles Vosk (français, anglais, turc ; licence Apache-2.0, environ 40 Mo chacun), téléchargés une fois. Utilise la reconnaissance Android si aucun modèle Vosk n'est installé.
- **Commandes locales** : « ouvre YouTube », « volume plus/moins », « joue », « pause », « suivant », « retour », « accueil », « applications récentes » (FR/EN/TR).
- **Support turcique** : interface en français, anglais et turc, logo en runes d'Orkhon, recherche phonétique des contacts adaptée aux langues turciques.
- **Interface Overlay Flottant** : accès rapide via un robot interactif déplaçable.
- **Rédaction & Documents** : modèles et export de lettres, emails et rapports en 9 formats (TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
- **Gestion des Contacts** : recherche phonétique intelligente, appel / SMS / WhatsApp avec confirmation, corrections apprises.
- **Notes** : création, recherche, épinglage, archivage, corbeille (30 jours), tags, export.
- **Multi-Device** : protocole de synchronisation locale de base avec jeton partagé (pas encore testé sur deux appareils).

### 🛡️ Confidentialité & Éthique

- **Zéro cloud par défaut** : vos données, contacts, conversations et votre voix restent sur votre appareil.
- **Logiciel libre** : licence GPL-3.0. Aucune dépendance propriétaire (pas de Google Play Services, pas de ML Kit).
- **Gratuit** : aucune publicité, aucun achat intégré, aucune version premium.

### 🚧 État du projet

- Phase 1 (socle : overlay, onboarding, paramètres) – terminée.
- Phase 2 (notes, contacts, rédaction, export) – terminée.
- Phase 3 (IA hors ligne, voix hors ligne) – terminée. Les bibliothèques natives sont compilées pour `arm64-v8a`, `armeabi-v7a` et `x86_64`.
- Phase 4 (contrôle d'applications, multi-appareils, écriture manuscrite, voix) – terminée, avec une limite :
  - Contrôle d'applications : le volume fonctionne directement ; « ouvre une application » passe par les intents Android ; lecture/pause/suivant/précédent et retour/accueil/applications récentes nécessitent le service d'accessibilité et l'accès aux notifications, activés par l'utilisateur dans les paramètres Android.
  - Synchronisation multi-appareils : serveur TCP + NSD et messages signés (`ORHUN1|jeton|commande|données`). L'appairage se fait dans Paramètres : saisir le même jeton sur les deux appareils, puis activer la synchronisation. Pas encore d'écran de découverte automatique des appareils ; pas encore testé sur deux appareils.
  - Écriture manuscrite : reconnaissance hors ligne d'un caractère à la fois (chiffres 0-9 et lettres majuscules A-Z) par comparaison avec des modèles de tracés intégrés ; un pad d'écriture est dans l'onglet Assistant.
  - Voix : lecture des réponses avec la voix du système Android ; la vitesse et la hauteur se règlent dans Paramètres. **Le clonage vocal n'est pas disponible** (aucun moteur de clonage hors ligne libre et léger n'est intégré).
- Pas encore testé sur un appareil Android réel.

---

## Türkçe

**Akıllı, özel ve çok cihazlı yapay zeka kişisel asistanı.**

Orhun AI, gelişmiş yapay zeka özellikleri sunarken maksimum gizliliği garanti eden, öncelikli olarak çevrimdışı çalışmak üzere tasarlanmış bir Android asistandır. Özellikle Türk dilleri desteği için optimize edilmiştir ve yenilikçi bir yüzen katman (overlay) arayüzü kullanır.

### ✨ Temel Özellikler

- **Çevrimdışı YZ**: llama.cpp ile özgür bir yerel dil modeli (doğrulanmış liste: Qwen2.5 0.5B, Qwen2.5 1.5B, Mistral 7B Instruct v0.3, hepsi Apache-2.0, GGUF) çalıştırır. Model bir kez Hugging Face'ten indirilir, sonra internetsiz çalışır.
- **Cihaza göre model seçimi**: Asistan sekmesi cihazın RAM'ini, boş depolamasını, çekirdek sayısını ve işlemci türünü okur. Bu cihaz için önerilen modeli gösterir, ağır modelleri (yetersiz RAM veya depolama) işaretler ve indirmelerini kapatır. İsteğe bağlı bir Hugging Face araması, cihaza sığan diğer özgür GGUF modellerini (yalnızca bilinen özgür lisanslar) bulur.
- **Çevrimdışı ses**: Vosk küçük modelleriyle konuşma tanıma (Fransızca, İngilizce, Türkçe; Apache-2.0, her biri yaklaşık 40 MB), bir kez indirilir. Vosk modeli yoksa Android tanıma kullanılır.
- **Yerel komutlar**: "YouTube'u aç", "sesi aç/kıs", "oynat", "duraklat", "sonraki", "geri", "ana ekran", "son uygulamalar" (FR/EN/TR).
- **Türk dilleri desteği**: Fransızca, İngilizce ve Türkçe arayüz, Orhun runeleri logosu, Türk dillerine uyarlanmış fonetik kişi arama.
- **Yüzen Katman Arayüzü**: Sürüklenebilir interaktif bir robot aracılığıyla hızlı erişim.
- **Yazım ve Belgeler**: Mektup, e-posta ve rapor şablonları; 9 formatta dışa aktarma (TXT, MD, HTML, CSV, JSON, RTF, DOCX, ODT, PDF).
- **Kişi Yönetimi**: Akıllı fonetik arama, onaylı arama / SMS / WhatsApp, öğrenilen düzeltmeler.
- **Notlar**: Oluşturma, arama, sabitleme, arşivleme, çöp kutusu (30 gün), etiketler, dışa aktarma.
- **Çoklu Cihaz**: Paylaşılan jetonla temel yerel eşitleme protokolü (henüz iki cihazda test edilmedi).

### 🛡️ Gizlilik ve Etik

- **Varsayılan Olarak Sıfır Bulut**: Verileriniz, kişileriniz, konuşmalarınız ve sesiniz cihazınızda kalır.
- **Açık Kaynak**: GPL-3.0 lisansı altında. Tescilli bağımlılık yok (Google Play Services yok, ML Kit yok).
- **Ücretsiz**: Reklam yok, uygulama içi satın alma yok, premium sürüm yok.

### 🚧 Proje Durumu

- Aşama 1 (temel: overlay, kurulum, ayarlar) – tamamlandı.
- Aşama 2 (notlar, kişiler, yazım, dışa aktarma) – tamamlandı.
- Aşama 3 (çevrimdışı YZ, çevrimdışı ses) – tamamlandı. Yerel kütüphaneler `arm64-v8a`, `armeabi-v7a` ve `x86_64` için derlendi.
- Aşama 4 (uygulama kontrolü, çoklu cihaz, el yazısı, ses) – tamamlandı, bir sınırla:
  - Uygulama kontrolü: ses doğrudan çalışır; "uygulama aç" Android intent'leriyle çalışır; oynat/duraklat/sonraki/önceki ve geri/ana ekran/son uygulamalar için kullanıcının Android ayarlarından etkinleştirdiği erişilebilirlik hizmeti ve bildirim erişimi gerekir.
  - Çoklu cihaz eşitleme: TCP + NSD sunucusu ve imzalı mesajlar (`ORHUN1|jeton|komut|veri`). Eşleştirme Ayarlar'da yapılır: iki cihazda aynı jetonu girin, sonra eşitlemeyi açın. Otomatik cihaz keşif ekranı henüz yok; iki cihazda test edilmedi.
  - El yazısı: tek seferde bir karakterin (0-9 rakamları ve A-Z büyük harfleri) yerleşik şablon eşleştirme ile çevrimdışı tanınması; Asistan sekmesinde bir yazı tahtası var.
  - Ses: yanıtlar Android sistem sesiyle okunur; hız ve perde Ayarlar'dan değiştirilebilir. **Ses klonlama kullanılamaz** (özgür ve hafif bir çevrimdışı klonlama motoru entegre edilmedi).
- Henüz gerçek bir Android cihazda test edilmedi.

---

**Developer**: HARPUTOGLU David  
**Email**: kasparof57@gmail.com  
**GitHub**: https://github.com/davidharputoglu/Orhun_AI  
**Copyright**: © 2026 HARPUTOGLU David - All rights reserved / Tüm hakları saklıdır
