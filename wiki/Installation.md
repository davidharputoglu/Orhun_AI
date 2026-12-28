# Installation sur téléphone / Phone installation / Telefona kurulum

[Français](#-français) · [English](#-english) · [Türkçe](#-türkçe)

---

## 🇫🇷 Français

Cette page explique comment installer Orhun sur un **téléphone Android**. Pour Android TV, voir le [README](https://github.com/davidharputoglu/Orhun_AI#readme).

### Avant de commencer

- **Système** : Android 11 ou plus (API 30). Android 10 et les versions antérieures ne sont pas pris en charge.
- **Espace libre** : l'APK d'essai pèse environ 160 Mo. Prévoyez plusieurs Go libres si vous ajoutez un modèle d'IA.
- **APK release signé** : la version 0.2.8 est disponible en APK release signé (`Orhun-v0.2.8.apk`). L'APK d'essai (`Orhun-v0.2.8-debug.apk`) est signé avec une clé debug et sert aux tests.
- **F-Droid** : Orhun n'est pas encore disponible sur F-Droid.

### Méthode 1 — Télécharger l'APK d'essai depuis GitHub Actions (recommandé)

1. Ouvrez [Actions → Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml) dans un navigateur. Une connexion GitHub est nécessaire.
2. Choisissez le dernier lancement réussi sur la branche `main` (coche verte).
3. En bas de la page, dans la section **Artifacts**, téléchargez `orhun-debug-apk`. C'est un fichier ZIP.
4. Décompressez le ZIP. Vous obtenez `app-debug.apk`.
5. Copiez `app-debug.apk` sur le téléphone (câble USB, e-mail, cloud, etc.).
6. Sur le téléphone, ouvrez le fichier avec le gestionnaire de fichiers. Android demande d'autoriser l'installation depuis une source inconnue pour cette application : autorisez, puis confirmez.
7. Si Google Play Protect affiche un avertissement (application signée en debug), choisissez **Plus de détails → Installer quand même**.
8. Appuyez sur **Installer**.

### Méthode 2 — Télécharger l'APK de la release GitHub

1. Ouvrez la [dernière release (v0.2.8)](https://github.com/davidharputoglu/Orhun_AI/releases/tag/v0.2.8).
2. Dans **Assets**, téléchargez `Orhun-v0.2.8.apk` ([lien direct](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8.apk)) pour la version release signée, ou `Orhun-v0.2.8-debug.apk` ([lien direct](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8-debug.apk)) pour la version d'essai.
3. Ouvrez le fichier sur le téléphone et autorisez l'installation depuis une source inconnue, comme à la méthode 1.

> La release v0.2.8 contient l'APK release signé `Orhun-v0.2.8.apk` et l'APK debug `Orhun-v0.2.8-debug.apk`. Si une version debug plus ancienne est installée, désinstallez-la avant d'installer l'APK release signé (signatures différentes).

### Méthode 3 — Installer par USB avec adb (développeurs)

1. Sur le téléphone : Paramètres → À propos du téléphone → touchez **Numéro de build** 7 fois pour activer les options de développeur.
2. Activez **Débogage USB** dans Options pour les développeurs.
3. Branchez le téléphone à l'ordinateur et acceptez la clé RSA.
4. Lancez :

   ```bash
   adb install app-debug.apk
   ```

5. Pour mettre à jour : `adb install -r app-debug.apk`. Si Android refuse à cause d'une signature différente : `adb uninstall com.harputoglu.orhun`, puis réinstallez. Attention : la désinstallation efface les données de l'application.

### Premier lancement

1. Ouvrez **Orhun** dans la liste des applications.
2. Suivez l'assistant de démarrage (onboarding). Il demande la langue, la police, le nom et la personnalité de l'IA, le thème, le mode internet, les permissions, etc.
3. Autorisez **Afficher par-dessus d'autres applications** pour le robot flottant, et les notifications (Android 13+).
4. L'application fonctionne hors ligne. Pour les réponses IA, choisissez un modèle compatible, par exemple Qwen2.5 0.5B (petit) ou 1.5B (plus précis). Un modèle plus grand comme Mistral 7B demande un téléphone puissant.
5. Les permissions (micro, contacts, accessibilité) sont optionnelles. Vous pouvez les accorder plus tard.

### Questions fréquentes

**« Application non installée »**

- Vérifiez que vous avez décompressé le ZIP et ouvert `app-debug.apk`, pas le ZIP.
- Vérifiez que le téléphone est sous Android 11 ou plus.
- Une ancienne version installée avec une autre signature bloque la mise à jour. Désinstallez l'ancienne version (cela efface ses données), puis réinstallez.
- Vérifiez l'espace libre.

**Play Protect bloque l'installation**

- C'est normal pour un APK signé en debug. Choisissez **Plus de détails → Installer quand même** si vous faites confiance à la source.

**Mise à jour vers une nouvelle version**

- Installez le nouvel APK par-dessus l'ancien. Gardez la même source (GitHub Actions ou release) pour garder la même signature.
- Un APK compilé localement avec votre propre clé debug peut avoir une autre signature : sauvegardez vos données avant toute désinstallation.

**« Pas de modèle d'IA »**

- L'APK n'inclut pas de modèle. Téléchargez ou importez un modèle GGUF compatible depuis l'application (Qwen2.5, Mistral). Sans modèle, les fonctions qui ne demandent pas d'IA restent disponibles (notes, commandes simples, etc.).

### Liens utiles

- [README](https://github.com/davidharputoglu/Orhun_AI#readme)
- [Guide utilisateur](https://github.com/davidharputoglu/Orhun_AI/blob/main/docs/GUIDES.md)
- [Compatibilité Android 11+](https://github.com/davidharputoglu/Orhun_AI/blob/main/docs/guides/20-compatibilite-android-11.md)
- [Actions Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml)
- [Releases](https://github.com/davidharputoglu/Orhun_AI/releases)
- [Signaler un problème](https://github.com/davidharputoglu/Orhun_AI/issues)

---

## 🇬🇧 English

This page explains how to install Orhun on an **Android phone**. For Android TV, see the [README](https://github.com/davidharputoglu/Orhun_AI#readme).

### Before you start

- **System**: Android 11 or later (API 30). Android 10 and older versions are not supported.
- **Free space**: the test APK is about 160 MB. Keep several GB free if you add an AI model.
- **Signed release APK**: version 0.2.8 is available as a signed release APK (`Orhun-v0.2.8.apk`). The test APK (`Orhun-v0.2.8-debug.apk`) is signed with a debug key and is for testing.
- **F-Droid**: Orhun is not on F-Droid yet.

### Method 1 — Download the test APK from GitHub Actions (recommended)

1. Open [Actions → Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml) in a browser. A GitHub sign-in is required.
2. Select the latest successful run on the `main` branch (green check mark).
3. At the bottom of the page, in the **Artifacts** section, download `orhun-debug-apk`. It is a ZIP file.
4. Unzip the file. You get `app-debug.apk`.
5. Copy `app-debug.apk` to the phone (USB cable, email, cloud, etc.).
6. On the phone, open the file with the file manager. Android asks to allow installation from an unknown source for this app: allow it, then confirm.
7. If Google Play Protect shows a warning (debug-signed app), choose **More details → Install anyway**.
8. Tap **Install**.

### Method 2 — Download the APK from the GitHub release

1. Open the [latest release (v0.2.8)](https://github.com/davidharputoglu/Orhun_AI/releases/tag/v0.2.8).
2. In **Assets**, download `Orhun-v0.2.8.apk` ([direct link](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8.apk)) for the signed release build, or `Orhun-v0.2.8-debug.apk` ([direct link](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8-debug.apk)) for the test build.
3. Open the file on the phone and allow installation from an unknown source, as in method 1.

> The v0.2.8 release contains the signed release APK `Orhun-v0.2.8.apk` and the debug APK `Orhun-v0.2.8-debug.apk`. If an older debug build is installed, uninstall it before installing the signed release APK (different signatures).

### Method 3 — Install over USB with adb (developers)

1. On the phone: Settings → About phone → tap **Build number** 7 times to turn on developer options.
2. Turn on **USB debugging** in Developer options.
3. Connect the phone to the computer and accept the RSA key.
4. Run:

   ```bash
   adb install app-debug.apk
   ```

5. To update: `adb install -r app-debug.apk`. If Android refuses because of a different signature: `adb uninstall com.harputoglu.orhun`, then install again. Warning: uninstalling erases app data.

### First launch

1. Open **Orhun** from the app list.
2. Follow the setup wizard (onboarding). It asks for language, font, AI name and personality, theme, internet mode, permissions, etc.
3. Allow **Display over other apps** for the floating robot, and notifications (Android 13+).
4. The app works offline. For AI answers, choose a compatible model, for example Qwen2.5 0.5B (small) or 1.5B (more accurate). A larger model such as Mistral 7B needs a powerful phone.
5. Permissions (microphone, contacts, accessibility) are optional. You can grant them later.

### FAQ

**"App not installed"**

- Make sure you unzipped the ZIP and opened `app-debug.apk`, not the ZIP.
- Make sure the phone runs Android 11 or later.
- An old version installed with a different signature blocks the update. Uninstall the old version (this erases its data), then install again.
- Check the free space.

**Play Protect blocks the installation**

- This is normal for a debug-signed APK. Choose **More details → Install anyway** if you trust the source.

**Update to a new version**

- Install the new APK over the old one. Keep the same source (GitHub Actions or release) to keep the same signature.
- An APK built locally with your own debug key can have a different signature: back up your data before uninstalling.

**"No AI model"**

- The APK does not include a model. Download or import a compatible GGUF model from the app (Qwen2.5, Mistral). Without a model, features that do not need AI still work (notes, simple commands, etc.).

### Useful links

- [README](https://github.com/davidharputoglu/Orhun_AI#readme)
- [User guide](https://github.com/davidharputoglu/Orhun_AI/blob/main/docs/GUIDES.md)
- [Android 11+ compatibility](https://github.com/davidharputoglu/Orhun_AI/blob/main/docs/guides/20-compatibilite-android-11.md)
- [Android CI Actions](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml)
- [Releases](https://github.com/davidharputoglu/Orhun_AI/releases)
- [Report an issue](https://github.com/davidharputoglu/Orhun_AI/issues)

---

## 🇹🇷 Türkçe

Bu sayfa Orhun'u bir **Android telefona** nasıl kuracağınızı anlatır. Android TV için [README](https://github.com/davidharputoglu/Orhun_AI#readme) dosyasına bakın.

### Başlamadan önce

- **Sistem**: Android 11 veya üstü (API 30). Android 10 ve önceki sürümler desteklenmez.
- **Boş alan**: deneme APK'sı yaklaşık 160 MB'dır. Bir YZ modeli eklerseniz birkaç GB boş alan ayırın.
- **İmzalı release APK'sı**: 0.2.8 sürümü imzalı release APK'sı olarak (`Orhun-v0.2.8.apk`) mevcuttur. Deneme APK'sı (`Orhun-v0.2.8-debug.apk`) debug anahtarıyla imzalanmıştır ve test içindir.
- **F-Droid**: Orhun henüz F-Droid'de yok.

### Yöntem 1 — Deneme APK'sını GitHub Actions'tan indirme (önerilen)

1. Tarayıcıda [Actions → Android CI](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml) sayfasını açın. GitHub oturumu gerekir.
2. `main` dalındaki son başarılı çalışmayı seçin (yeşil onay işareti).
3. Sayfanın altındaki **Artifacts** bölümünden `orhun-debug-apk` dosyasını indirin. Bu bir ZIP dosyasıdır.
4. ZIP dosyasını açın. `app-debug.apk` dosyasını elde edersiniz.
5. `app-debug.apk` dosyasını telefona kopyalayın (USB kablosu, e-posta, bulut vb.).
6. Telefonda dosyayı dosya yöneticisiyle açın. Android, bu uygulama için bilinmeyen kaynaklardan kurulum izni ister: izin verin ve onaylayın.
7. Google Play Protect bir uyarı gösterirse (debug imzalı uygulama), **Daha fazla ayrıntı → Yine de yükle** seçeneğini seçin.
8. **Yükle** düğmesine dokunun.

### Yöntem 2 — GitHub release APK'sını indirme

1. [Son release (v0.2.8)](https://github.com/davidharputoglu/Orhun_AI/releases/tag/v0.2.8) sayfasını açın.
2. **Assets** bölümünden imzalı release sürümü için `Orhun-v0.2.8.apk` ([doğrudan bağlantı](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8.apk)), deneme sürümü için `Orhun-v0.2.8-debug.apk` ([doğrudan bağlantı](https://github.com/davidharputoglu/Orhun_AI/releases/download/v0.2.8/Orhun-v0.2.8-debug.apk)) dosyasını indirin.
3. Dosyayı telefonda açın ve yöntem 1'deki gibi bilinmeyen kaynaklardan kuruluma izin verin.

> v0.2.8 release'i imzalı release APK'sı `Orhun-v0.2.8.apk` ve debug APK'sı `Orhun-v0.2.8-debug.apk` dosyalarını içerir. Daha eski bir debug sürümü kuruluysa, imzalı release APK'sını kurmadan önce onu kaldırın (imzalar farklıdır).

### Yöntem 3 — USB ile adb kullanarak kurma (geliştiriciler)

1. Telefonda: Ayarlar → Telefon hakkında → **Derleme numarası** üzerine 7 kez dokunun ve geliştirici seçeneklerini açın.
2. Geliştirici seçeneklerinde **USB hata ayıklama** öğesini açın.
3. Telefonu bilgisayara bağlayın ve RSA anahtarını kabul edin.
4. Şu komutu çalıştırın:

   ```bash
   adb install app-debug.apk
   ```

5. Güncelleme için: `adb install -r app-debug.apk`. Android farklı imza nedeniyle reddederse: önce `adb uninstall com.harputoglu.orhun`, sonra yeniden kurun. Dikkat: kaldırma işlemi uygulama verilerini siler.

### İlk açılış

1. Uygulama listesinden **Orhun**'u açın.
2. Başlangıç sihirbazını (onboarding) izleyin. Dil, yazı tipi, YZ adı ve kişiliği, tema, internet modu, izinler vb. sorulur.
3. Yüzen robot için **Diğer uygulamaların üzerinde göster** iznini ve bildirim iznini (Android 13+) verin.
4. Uygulama çevrimdışı çalışır. YZ yanıtları için uyumlu bir model seçin; örneğin Qwen2.5 0.5B (küçük) veya 1.5B (daha kesin). Mistral 7B gibi daha büyük bir model güçlü bir telefon ister.
5. İzinler (mikrofon, kişiler, erişilebilirlik) isteğe bağlıdır. Daha sonra da verebilirsiniz.

### Sık sorulan sorular

**"Uygulama yüklenemedi"**

- ZIP dosyasını açtığınızdan ve ZIP'i değil `app-debug.apk` dosyasını açtığınızdan emin olun.
- Telefonun Android 11 veya üstü olduğundan emin olun.
- Farklı imzayla kurulmuş eski bir sürüm güncellemeyi engeller. Eski sürümü kaldırın (verileri silinir) ve yeniden kurun.
- Boş alanı kontrol edin.

**Play Protect kurulumu engelliyor**

- Debug imzalı APK için bu normaldir. Kaynağa güveniyorsanız **Daha fazla ayrıntı → Yine de yükle** seçeneğini seçin.

**Yeni sürüme güncelleme**

- Yeni APK'yı eskisinin üzerine kurun. Aynı imzayı korumak için aynı kaynağı kullanın (GitHub Actions veya release).
- Kendi debug anahtarınızla yerel olarak derlenen APK farklı imzaya sahip olabilir: kaldırmadan önce verilerinizi yedekleyin.

**"YZ modeli yok"**

- APK bir model içermez. Uygulamadan uyumlu bir GGUF modeli indirin veya içe aktarın (Qwen2.5, Mistral). Model olmadan YZ gerektirmeyen işlevler çalışır (notlar, basit komutlar vb.).

### Faydalı bağlantılar

- [README](https://github.com/davidharputoglu/Orhun_AI#readme)
- [Kullanım kılavuzu](https://github.com/davidharputoglu/Orhun_AI/blob/main/docs/GUIDES.md)
- [Android 11+ uyumluluğu](https://github.com/davidharputoglu/Orhun_AI/blob/main/docs/guides/20-compatibilite-android-11.md)
- [Android CI Actions](https://github.com/davidharputoglu/Orhun_AI/actions/workflows/android.yml)
- [Release'ler](https://github.com/davidharputoglu/Orhun_AI/releases)
- [Sorun bildir](https://github.com/davidharputoglu/Orhun_AI/issues)
