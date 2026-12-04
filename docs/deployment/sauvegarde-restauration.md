# Sauvegarde et restauration — MongoDB Atlas

Sous-sprint sécurisation (session du 04/12), avant tout déploiement Render.

## Pourquoi un workflow planifié

Le cluster Atlas **M0** (niveau gratuit) n'inclut pas de sauvegarde automatique continue
(fonctionnalité réservée aux clusters payants, M10+). `.github/workflows/mongodb-backup.yml`
compense : un `mongodump` quotidien (02:00 UTC), conservé comme **artefact GitHub Actions
pendant 7 jours**.

Ce n'est pas un remplacement complet d'une vraie politique de sauvegarde (rétention courte,
pas de point-in-time recovery), mais suffisant pour un projet étudiant : il protège contre
une suppression ou corruption accidentelle découverte sous 7 jours.

## Où trouver une sauvegarde

1. Onglet **Actions** du dépôt GitHub → workflow **Sauvegarde MongoDB Atlas**.
2. Choisir un run (quotidien, ou lancé manuellement via **Run workflow** / `workflow_dispatch`).
3. Télécharger l'artefact `oliveconnect-mongodb-backup-<run_id>` (fichier `oliveconnect-backup.gz`).

En ligne de commande (GitHub CLI) :

```bash
gh run list --workflow=mongodb-backup.yml
gh run download <run-id> --name oliveconnect-mongodb-backup-<run_id>
```

## Procédure de restauration

**Préalable** : installer [MongoDB Database Tools](https://www.mongodb.com/try/download/database-tools)
(fournit `mongorestore`) si ce n'est pas déjà fait — la même suite d'outils que celle installée
par le workflow de sauvegarde.

```bash
mongorestore --uri="<MONGODB_URI cible>" --archive=oliveconnect-backup.gz --gzip --drop
```

- `<MONGODB_URI cible>` : la base vers laquelle restaurer (Atlas de production, ou un cluster/
  une instance locale pour inspecter une sauvegarde sans toucher à la production).
- **`--drop` est destructif** : chaque collection présente dans l'archive est supprimée puis
  recréée avant d'y réinjecter les documents sauvegardés — toute donnée écrite dans ces
  collections *après* la sauvegarde est perdue. C'est le comportement voulu pour une
  restauration de reprise après incident (revenir à un état cohérent connu), mais **jamais**
  à exécuter contre la base de production sans confirmation explicite, et jamais sans avoir
  d'abord vérifié qu'on restaure la bonne archive vers la bonne cible.
- Sans `--drop`, `mongorestore` fusionne avec les données existantes (les documents de même
  `_id` ne sont pas écrasés par défaut) — plus sûr pour une inspection ponctuelle, mais ne
  reproduit pas fidèlement l'état sauvegardé si la base cible a évolué depuis.

### Vérification après restauration

Contrôler au moins :
- `db.utilisateurs.countDocuments()` et la présence du compte administrateur
  (`OLIVECONNECT_ADMIN_EMAIL`, cf. `docs/deployment/render.md` pour les variables Render).
- Les index attendus sont bien recréés (`db.vergers.getIndexes()` doit inclure l'index
  2dsphere sur `localisation`, cf. `docs/conception/02-schema-nosql.md`) : `mongorestore`
  restaure aussi les index présents dans l'archive, mais une vérification reste prudente
  avant de remettre le service en production.

## Secrets requis (à ne jamais committer)

- **Render** (Dashboard → service backend → Environment) : `MONGODB_URI` — l'URI de
  connexion Atlas utilisée par l'application elle-même.
- **GitHub** (repo → Settings → Secrets and variables → Actions) : `MONGODB_URI` — la même
  URI Atlas (ou un utilisateur Atlas dédié en lecture seule, voir ci-dessous), utilisée
  uniquement par le workflow de sauvegarde.

**Recommandé** : créer dans Atlas un utilisateur de base de données dédié avec le rôle
`read` uniquement (pas `readWrite`) pour le secret GitHub — le workflow de sauvegarde n'a
besoin que de lire, et un secret GitHub compromis ne doit pas permettre d'écrire dans la
base de production.
