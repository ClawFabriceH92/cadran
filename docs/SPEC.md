# Spécification — Cadran (écran d'ambiance paysage)

## Décisions de cadrage (validées le 22/12/2026)

| Décision | Valeur retenue | Conséquence technique |
|---|---|---|
| Format d'affichage | « Ciel » (n° 5 des maquettes) | une seule page, plus de sélecteur de format |
| Orientation | paysage | `sensorLandscape`, cadre 844 × 390 mis à l'échelle |
| Animal | chat par défaut, chien au choix | appui long sur la tête, mémorisé en `localStorage` |
| Mode concentration | double tap : il ne reste que l'horloge | classe `focus` sur le cadre, double tap inverse |
| Luminosité | 80 % → 5 % après 45 s → 100 % 10 s sur notification | `screenBrightness` + `NotificationListenerService` |
| Capteur de lumière | seuil nuit < 15 lx | `SensorManager.TYPE_LIGHT` poussé dans la page |
| Présence | `GET http://192.168.0.191:666/presence` (15 s) | endpoint à exposer côté ARGOS ; défaut présent |
| Météo | Open-Meteo, Asnières 48.9167 / 2.2833 | `fetch` dans la page (CORS `*` vérifié) |
| Mise à jour | GitHub release roulante `latest` + `version.json` | updater repris de notes-de-frais |

## Points encore à brancher

- **Présence** : le serveur ARGOS doit répondre sur `/presence`. Le téléphone de Fabrice
  est identifié par ARP (MAC) ; la MAC n'est pas connue à ce jour. Une fois fournie, un
  veilleur (ping toutes les 10 s) écrit l'état lu par cet endpoint.
- **Notification access** : à accorder une fois sur le téléphone (Réglages → Accès aux
  notifications → Cadran). L'app affiche une pastille « Autoriser l'accès aux
  notifications » tant que ce n'est pas fait.

## Hors périmètre v1

- Mode portrait, autres formats, sélecteur de thème, minuteur, transports, agenda.
- Contrôle de la charge de la batterie (à faire côté prise, pas côté app).
