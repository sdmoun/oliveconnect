# OliveConnect — règles pour Claude Code
- Au début de chaque session, lis docs/A_FAIRE.md et rappelle-moi la prochaine étape.
## Contexte
- Sujet : docs/cours/Projet_OliveConnect_ING_INFO.pdf. État : docs/cours/RAPPORT_AVANCEMENT.md. Conception : docs/conception/.
- Cours de référence : "docs/cours/ChapitreIII BigDataET NOSQL.pdf". Toute décision de schéma
  ou d'index doit être justifiée avec les termes et critères de ce cours
  (méthode en 4 étapes, imbriquer/référencer, motifs, règle ESR, explain).
- Le correcteur vérifie la cohérence diagramme de classes ↔ schéma NoSQL ↔ code ↔ déploiement.
  Toute modification d'une entité doit être répercutée dans docs/conception/ ;
  ConceptionCoherenceTest (mvn test) échoue sinon.

## Architecture backend (obligatoire)
- Package par domaine, avec sous-packages controller/ service/ repository/ entity/ dto/ .
- Controller : HTTP + @PreAuthorize + DTO uniquement, jamais d'accès Repository.
- Service : règles métier, manipule des entités, lève des exceptions métier.
- Repository : interfaces Spring Data MongoDB ; MongoTemplate seulement pour agrégations/updates atomiques.
- Injection par constructeur uniquement.

## Frontend
- Angular 22 standalone, signals, inject(), pas de suffixe .component.
- Les rôles de app.routes.ts doivent correspondre aux @PreAuthorize.

## Méthode de travail
- Je suis étudiant et j'apprends : avant d'écrire du code, explique l'approche et pourquoi.
- Après chaque modification : mvn test (backend) et ng build (frontend) doivent passer.