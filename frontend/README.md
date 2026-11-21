# OliveConnect — Frontend

Interface Angular (standalone components, signals) de la plateforme
OliveConnect. Consomme l'API Spring Boot du dossier `../backend`.

## Démarrage

L'API doit tourner sur `http://localhost:8080` (voir `../backend/README.md`).
`src/environments/environment.development.ts` pointe déjà vers cette URL.

```bash
npm install
ng serve
```

Ouvrir `http://localhost:4200/`.

## Organisation

- `core/` : modèles TypeScript (miroir des DTO backend), services HTTP par
  domaine, intercepteur JWT, guards de rôle.
- `layout/` : barre de navigation adaptée au rôle connecté, menu de
  notifications.
- `features/` : une page par cas d'utilisation (auth, vergers/carte
  interactive, alertes, récoltes, ressources/tournées, pressoir, tableau de
  bord), organisées par module métier comme le backend.

Les rôles et droits d'accès par route sont déclarés dans `app.routes.ts`
(`roleGuard([...])`), à tenir synchronisés avec les `@PreAuthorize` du
backend.

## Développement

## Code scaffolding

Angular CLI includes powerful code scaffolding tools. To generate a new component, run:

```bash
ng generate component component-name
```

For a complete list of available schematics (such as `components`, `directives`, or `pipes`), run:

```bash
ng generate --help
```

## Building

To build the project run:

```bash
ng build
```

This will compile your project and store the build artifacts in the `dist/` directory. By default, the production build optimizes your application for performance and speed.

## Running unit tests

To execute unit tests with the [Vitest](https://vitest.dev/) test runner, use the following command:

```bash
ng test
```

## Running end-to-end tests

For end-to-end (e2e) testing, run:

```bash
ng e2e
```

Angular CLI does not come with an end-to-end testing framework by default. You can choose one that suits your needs.

## Additional Resources

For more information on using the Angular CLI, including detailed command references, visit the [Angular CLI Overview and Command Reference](https://angular.dev/tools/cli) page.
