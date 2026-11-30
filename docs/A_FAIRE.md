# À reprendre — session du 28/11

## URGENT : master est cassé sur GitHub
Le commit des transactions (@Transactional sur planifier) a été poussé
alors que MongoDB local n'est pas en replica set → planifier une tournée échoue.

## Étapes pour finir les transactions
1. mongod.cfg (C:\Program Files\MongoDB\Server\8.3\bin\mongod.cfg),
   ouvert avec le Bloc-notes en administrateur :
   remplacer `#replication:` par
       replication:
         replSetName: "rs0"
   (2 espaces, pas de tabulation)
2. PowerShell admin : Restart-Service -Name MongoDB ; Get-Service MongoDB → Running
3. mongosh :
   rs.initiate({ _id: "rs0", members: [ { _id: 0, host: "localhost:27017" } ] })
   rs.status().members[0].stateStr → 'PRIMARY'
4. Claude Code : URI avec ?replicaSet=rs0 dans application.yml,
   mise à jour de Testcontainers (pas 1.20.4), @Testcontainers(disabledWithoutDocker = true),
   mvn test
5. Tester « planifier une tournée » dans le navigateur
6. Commit « Finalisation des transactions : replica set local, URI rs0, Testcontainers à jour » + push

## Ensuite (ordre conseillé)
- Vérifier index TTL notifications + unique statistiques (getIndexes)
- 05-requetes-et-index.md + script explain.js + captures
- Écran gestion des comptes, modifier récolte, géolocalisation
- Tests métier du tableau 8.4 du rapport
- Déploiement Ubuntu (replica set à configurer aussi sur le serveur)
- Rapport final


# À reprendre

## D'abord
1. Créer un chef d'équipe via Swagger (POST /api/utilisateurs, rôle CHEF_EQUIPE)
2. Tester « planifier une tournée » dans le navigateur (récolte de « nour » validée + ressource + chef)
3. Si OK → git push (le dernier commit n'est PAS encore poussé)

## Ensuite
- Écran « Gestion des comptes » (admin) : créer les 4 profils (prompt prêt dans la conversation)
- Formulaire verger : saisie des parcelles (diagramme 1..*, variétés pour la carte)
- Vérifier index TTL notifications + unique statistiques (getIndexes)
- 05-requetes-et-index.md + explain.js + captures
- Tests métier du tableau 8.4 du rapport
- Déploiement Ubuntu (replica set aussi sur le serveur)
- Rapport final
- Planifier tournée : afficher le nom du verger et de l'agriculteur pour chaque récolte (et date au format français)