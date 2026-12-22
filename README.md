# Roulis

Application web pour piloter un droïde Sphero BB-8 en Bluetooth, depuis Chrome sur Android ou sur ordinateur.

Projet personnel non officiel, sans lien avec Sphero, Disney ou Lucasfilm.

## Fonctions

- Joystick, vitesse maximale et couleur des lumières
- Réglage de l'avant du droïde
- Trajet dessiné au doigt (distances approximatives)
- Gestes, sons et patrouille
- Bouton STOP toujours visible
- Mode simulation, sans droïde

## Utilisation

La page doit être ouverte en `https://` : le Bluetooth ne fonctionne pas depuis un fichier local.

1. Activez le Bluetooth et la localisation du téléphone.
2. Posez BB-8 sur son socle pour le réveiller.
3. Touchez **Connecter** et choisissez « BB-… ».
4. Réglez l'onglet **Avant** avant de rouler.

## État

Première version, testée avec un droïde simulé. Les essais sur un vrai BB-8 restent à faire.

## Crédit

Protocole Bluetooth vérifié avec la bibliothèque libre [spherov2](https://pypi.org/project/spherov2/).
