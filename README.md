# MyDroidBot

Application web pour piloter un droïde Sphero BB-8 en Bluetooth, depuis Chrome sur Android ou sur ordinateur.

Projet personnel non officiel, sans lien avec Sphero, Disney ou Lucasfilm. **Réservé à un usage personnel** : voir les [conditions d'utilisation](CONDITIONS.md).

## Fonctions

- Joystick, vitesse maximale et couleur des lumières
- Réglage de l'avant du droïde
- Trajet dessiné au doigt (distances approximatives)
- 15 gestes avec sons, et patrouille autonome
- Éditeur pour créer ses propres gestes
- Sons personnels, choisis et conservés sur le téléphone
- Commandes vocales en français (Chrome envoie la voix à son service de reconnaissance ; Internet nécessaire)
- Réglage de la sensibilité aux chocs et des distances
- Bouton STOP toujours visible
- Mode simulation, sans droïde

## Utilisation

La page doit être ouverte en `https://` : le Bluetooth ne fonctionne pas depuis un fichier local.

1. Activez le Bluetooth et la localisation du téléphone.
2. Posez BB-8 sur son socle pour le réveiller.
3. Touchez **Connecter** et choisissez « BB-… ».
4. Réglez l'onglet **Avant** avant de rouler.

## État

La connexion et les commandes de base fonctionnent sur un vrai BB-8. Les commandes vocales, l'éditeur de gestes et la nouvelle patrouille n'ont été testés qu'avec un droïde simulé.

## Crédits

Interface adaptée du « Free Sci-Fi Command UI Starter Kit » de CraftPixel, dont les fichiers d'origine ne sont pas redistribués ici.

Protocole Bluetooth vérifié avec la bibliothèque libre [spherov2](https://pypi.org/project/spherov2/).
