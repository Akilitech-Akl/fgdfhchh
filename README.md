# Discipline 🔒

Application Android qui **verrouille ton téléphone** selon ton programme journalier.

- **Tâches à cocher** — ex. « Prier » à 05:00 : dès l'heure arrivée, le téléphone est bloqué
  tant que tu n'as pas coché la tâche. « Anglais avec Claude » à 20:00 : idem (et l'app Claude
  reste ouverte pendant ce temps pour que tu puisses travailler).
- **Sessions bloquées** — ex. « Lecture » de 21:30 à 22:30 : tout est bloqué pendant la plage.
- **Focus maintenant** — 25 / 50 / 90 minutes de blocage immédiat.
- **Apps autorisées** — téléphone, WhatsApp, SMS, Chrome, réveil… (modifiable).
  Les appels fonctionnent **toujours**. YouTube, Instagram, TikTok et le reste sont bloqués.
- **Anti-triche** — mode strict (rien n'est modifiable pendant un blocage), Paramètres et
  désinstallation bloqués pendant un blocage, pause d'urgence limitée (5 min, 2×/jour, en
  recopiant une phrase).
- Série 🔥 de jours où toutes les tâches ont été faites.

Tout reste sur le téléphone : aucun compte, aucune connexion Internet.

## Installer sur ton téléphone

1. Sur ton téléphone, ouvre la page **Releases** de ce dépôt GitHub et télécharge
   `Discipline.apk` (dernière version).
2. Ouvre le fichier → autorise « installer des applications inconnues » pour ton navigateur
   si Android le demande → **Installer**. (Si Play Protect avertit : « Installer quand même ».)
3. Ouvre **Discipline**. La carte « Protection désactivée » te guide :
   - **Android 13 et plus** : *Infos de l'appli → menu ⋮ (en haut à droite) →
     « Autoriser les paramètres restreints »*. (Sans ça, Android grise l'option.)
   - Puis *Accessibilité → Applications installées → Discipline → Activer*.
4. Règle ton programme dans l'onglet **Programme**, et tes apps dans l'onglet **Apps**.

> Xiaomi / Oppo / Huawei… : mets aussi Discipline en « Pas de restriction » dans la gestion
> de batterie, sinon le système peut couper le service.

## Développement

Kotlin + Jetpack Compose, minSdk 26 (Android 8). Chaque push sur GitHub compile l'APK
(workflow `.github/workflows/build.yml`) et le publie dans une Release.

```
./gradlew assembleRelease   # nécessite le SDK Android
```

Le blocage repose sur un `AccessibilityService` (`GuardService`) qui détecte l'application au
premier plan et affiche `BlockActivity` si elle n'est pas autorisée pendant un blocage.
La clé de signature `app/debug.keystore` est volontairement versionnée pour que les mises à
jour s'installent par-dessus (application personnelle, pas destinée au Play Store).
