# Test caméra SOS VDG (iPhone 13 + Mac)

But : savoir si le suivi par caméra tient dans une galerie sombre. L'appli n'enregistre aucune image et n'envoie rien.
Elle est séparée de SOS VDG : elle ne montre pas ta carte, elle mesure seulement.

## Installer (une fois)

Avant tout : l'iPhone doit avoir iOS 17 ou plus récent.

1. Sur le Mac, installe **Xcode** depuis l'App Store (gratuit, plusieurs Go). La version actuelle demande macOS 26.6 ou plus récent. Si l'App Store refuse, note ta version de macOS (menu Pomme > À propos de ce Mac) et dis-la à Claude.
2. Ouvre Xcode une première fois et accepte d'installer le composant **iOS** s'il le propose.
3. Dézippe `test-camera.zip`, puis double-clique sur **TestCamera.xcodeproj**.
4. Menu **Xcode > Settings > Accounts** (ou Apple Accounts) : ajoute ton compte Apple habituel. Le compte gratuit suffit.
5. Dans la fenêtre du projet : clique sur l'icône bleue **TestCamera** tout en haut à gauche, puis sur la cible **TestCamera**, onglet **Signing & Capabilities**. Dans **Team**, choisis ton nom suivi de « (Personal Team) ».
6. Branche l'iPhone au Mac avec un câble, déverrouille-le et touche **Se fier**.
7. En haut de la fenêtre Xcode, choisis ton iPhone dans la liste des appareils, puis clique sur le bouton **▶**.
8. L'iPhone demande le **mode développeur** : Réglages > Confidentialité et sécurité > Mode développeur, active-le, l'iPhone redémarre, confirme. Clique de nouveau sur ▶.
9. Si l'iPhone affiche « Développeur non approuvé » : Réglages > Général > VPN et gestion de l'appareil, touche ton compte, puis **Faire confiance**. Il faut du réseau à ce moment-là.

Avec un compte gratuit, l'appli cesse de s'ouvrir au bout de **7 jours**. Il suffit de rebrancher l'iPhone et de refaire ▶. Fais-le la veille d'une descente, puis ouvre l'appli une fois avec du réseau et une fois en mode avion.

Quand tu n'en as plus besoin, tu peux désactiver le mode développeur au même endroit.

## Faire le test

Tiens le téléphone devant toi, la caméra vers l'avant, pas vers le sol ni collée à un mur. Regarde où tu marches, pas l'écran.

1. **Chez toi, lumière allumée** : pose-toi sur un repère, Démarrer, fais une boucle d'une trentaine de mètres, reviens exactement au repère, Arrêter. « Du départ » doit être proche de 0.
2. **Dans le noir** (cave, parking, couloir éteint), avec ta lampe frontale : la même boucle. Recommence avec la lampe du téléphone.
3. **Sous terre, dans une zone que tu connais bien** : un aller entre deux points que tu reconnais, en un test, puis le retour par le même chemin, en un autre test. Note les deux points : les deux distances doivent être presque égales, et Claude les comparera à la carte.

Après chaque test, touche **Partager le résultat** et envoie le texte à Claude, en précisant le lieu et l'éclairage.

## Lire le résultat

- **Parcouru** : à comparer à la distance réelle.
- **Du départ** : après une boucle, c'est l'erreur. Si ARKit reconnaît le départ, il se corrige tout seul : regarde aussi « Corrections brusques » et la distance.
- **Perdu** : part du temps où la caméra ne suivait plus. C'est le chiffre le plus important dans le noir.
