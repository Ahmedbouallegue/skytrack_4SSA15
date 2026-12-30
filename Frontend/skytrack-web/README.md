# SkyTrack Web (Angular 21)

Interface d'administration pour tester le backend SkyTrack.

1. À la racine du dépôt : `docker compose up -d --build`
2. Ici : `npm install` puis `npm start`, et ouvrir http://localhost:4200

Les URL sont dans `src/environments/environment.ts`. `proxy.conf.json` redirige `/api` vers l'API Gateway
et `/health/<service>` vers l'actuator de chaque service.
Un déploiement de `ng build` demande donc un reverse proxy équivalent.

Tests unitaires : `npm test`.
