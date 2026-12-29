# SOS VDG pour Android

Même appli que la version web (`../index.html`), dans une vraie appli Android (8 et plus), sans Play Store.
La version web n'est pas modifiée : `patch-web.py` en fabrique une copie adaptée à chaque construction, et s'arrête si un passage attendu a changé.

- `web/android.js` : pont entre la page et les capteurs natifs, messages selon le téléphone.
- `src/` : capteurs (`Motion`, `Heading`), lecture des grandes cartes par morceaux (`MapImport`), écran (`MainActivity`).
- `build.sh` : construction et signature. La clé de signature n'est **jamais** dans ce dépôt public. Augmenter `CODE` à chaque version.

Aucune carte dans ce dépôt ni dans l'APK. L'appli ne demande rien au réseau.
