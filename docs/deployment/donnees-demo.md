# Données de démo — comptes agriculteur et vergers

## Pourquoi ce remplacement

`backend/data-import/meteo.json` et `capteurs-maturite.json` référençaient initialement
deux vraies adresses email personnelles (pour que les données de démo correspondent aux
vergers réels créés manuellement pendant le développement). Remplacées dans le HEAD par
deux comptes de démo (`agriculteur1@oliveconnect.tn`, `agriculteur2@oliveconnect.tn`) —
l'historique Git n'est pas réécrit (voir l'audit dans le plan de la session « Administration
et sécurité des serveurs Web »).

Ce remplacement casse la résolution habituelle des vergers par `(nom, email)`
(`DonneeExterneImportService.resoudreVerger`) tant que ces deux comptes et leurs vergers
n'existent pas réellement en base — `scripts/seed-demo-locale.sh` les recrée.

## Utilisation

```bash
docker compose up -d
./scripts/seed-demo-locale.sh
```

Recrée, via la vraie API REST (jamais une insertion Mongo directe — exerce les règles
métier réelles) :

- deux comptes `AGRICULTEUR` : `agriculteur1@oliveconnect.tn` / `agriculteur2@oliveconnect.tn`
  (mot de passe : `DemoAgri2026!`, une valeur de démo, pas un secret réel), inscrits puis
  validés par l'admin (un agriculteur ne peut être créé que par inscription publique, jamais
  directement par un administrateur — voir `UtilisateurService.ROLES_CREABLES_PAR_ADMIN`) ;
- trois vergers, mêmes noms que les fichiers d'import : `alibey` et `verger sioud` pour
  `agriculteur1`, `vergerammouna` pour `agriculteur2`.

**Idempotent** : un rejeu n'inscrit pas deux fois le même agriculteur (409 détecté) ni ne
duplique un verger déjà créé (vérifié par nom avant création — un nom dupliqué chez le même
agriculteur serait sinon rejeté par l'import, cf. `DonneeExterneImportServiceTest`).

**Pourquoi le script met ~1 minute** : les routes `/api/auth/*` sont limitées à 5
requêtes/minute/IP par nginx (voir `docs/deployment/serveur-web.md`) ; le script attend
~13 s entre chaque appel à ces routes pour ne jamais se bloquer lui-même en 429.

Une fois le script exécuté, déclencher l'import (`POST /api/donnees-externes/importer`,
rôle ADMINISTRATEUR) ou attendre le prochain passage planifié (`IMPORT_CRON`) pour que
`meteo.json`/`capteurs-maturite.json` résolvent ces vergers.

## Ordre des opérations

1. `docker compose up -d` (démarre Mongo, initie le replica set, génère le certificat local,
   démarre backend et frontend — l'import automatique au démarrage du backend s'exécute
   *avant* que ce script n'ait eu le temps de créer les comptes/vergers : c'est normal que
   le tout premier import rejette `meteo.json`/`capteurs-maturite.json`, visible sur l'écran
   admin « Imports » ou dans les logs du conteneur `backend`).
2. `./scripts/seed-demo-locale.sh`
3. Rejouer l'import (`POST /api/donnees-externes/importer` ou attendre `IMPORT_CRON`).
