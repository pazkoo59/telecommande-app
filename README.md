# Télécommande (Samsung + Bbox)

Appli Android perso pour piloter la télé Samsung Smart TV et le décodeur Bbox (Android TV) sur le wifi de la maison.

- Onglet **Télé Samsung** : WebSocket sécurisé (port 8002). Au premier envoi, accepter la demande qui s'affiche sur la télé.
- Onglet **Bbox** : protocole Android TV Remote v2. Dans ⚙, « Associer la Bbox » : un code à 6 caractères s'affiche sur la télé, le saisir dans l'appli. Une seule fois.
- Touches : marche/arrêt, source, TV, accueil, flèches, OK, retour, menu, info, guide, volume, chaînes, lecture, pavé numérique, Netflix, Prime Video.
- Volume : par défaut toujours sur la télé, même depuis l'onglet Bbox (réglable dans ⚙).

## Compiler

Chaque push sur `main` compile l'APK et le publie dans *Releases > latest*.

Pour que les mises à jour s'installent par-dessus, ajouter les secrets `KEYSTORE_B64` et `SIGNING_PASSWORD` (Settings > Secrets and variables > Actions). Sans eux, une clé est générée à chaque compilation.
