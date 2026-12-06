# Administration et sécurité des serveurs Web — Nginx durci

Sous-sprint de sécurisation du déploiement local (`docker compose up`), priorité du module
« Administration et sécurité des serveurs Web ». Render reste un déploiement bonus,
compatible avec la même configuration Nginx (voir § Spécificités Render en fin de document).

## Architecture

Un seul jeu de règles partagé entre les deux modes (`TLS_MODE=local` par défaut,
`TLS_MODE=render` sur Render) :

| Fichier | Rôle |
|---|---|
| `frontend/nginx/global.conf.template` | contexte `http{}` : upstream backend, zones de rate limit, cache, gzip |
| `frontend/nginx/en-tetes-securite.conf` | en-têtes de sécurité — réinclus explicitement partout où nginx perd l'héritage (voir piège documenté dans le fichier) |
| `frontend/nginx/emplacements-partages.conf.template` | toutes les `location{}` : API, blocages, cache, statique — commun aux deux modes |
| `frontend/nginx/serveur-local.conf.template` | certificat auto-signé, redirection 80→443, HSTS court |
| `frontend/nginx/serveur-render.conf.template` | un seul port (`${PORT}`), IP réelle via X-Forwarded-For, HSTS long |
| `frontend/nginx/docker-entrypoint-nginx.sh` | choisit et rend la configuration selon `TLS_MODE` |

## Tableau de preuve

Toutes les commandes supposent `docker compose up -d` démarré et `https://localhost`
joignable. Reproduites automatiquement par `scripts/verifier-nginx.sh` /
`scripts/verifier-nginx.ps1`.

| # | Mesure | Directive(s) | Risque couvert / gain attendu | Commande de preuve | Résultat attendu |
|---|---|---|---|---|---|
| 1 | Redirection HTTP→HTTPS | `return 301 https://$host$request_uri;` (port 80, mode local) | Un visiteur sur un lien/bookmark en `http://` reste sans le savoir en clair (interception, modification en transit) | `curl -s -o /dev/null -w "%{http_code} %{redirect_url}" http://localhost/` | `301` + `Location: https://localhost/` |
| 2 | HSTS | `add_header Strict-Transport-Security ...` | Empêche un downgrade HTTPS→HTTP après la première visite (sslstrip) | `curl -sk -D - -o /dev/null https://localhost/ \| grep -i strict-transport` | `max-age=300` (local) — voir § HSTS court en local |
| 3 | Rate limit `/api/auth/` | `limit_req_zone ... rate=5r/m;` `limit_req zone=zone_auth burst=5 nodelay;` | Force brute / énumération de comptes sur connexion-inscription, sans bloquer un utilisateur qui se trompe une fois de mot de passe (voir § Rafale vs force brute) | 7 requêtes rapides (voir § Sécurité de la démo) | les 6 premières passent (401/201/...), la 7ᵉ `429` |
| 3bis | Corps JSON sur 429/413 | `error_page 429/413 = @erreur_... ; return ... '{"timestamp":...,"status":...,"error":...,"message":"...","details":[]}';` | Sans ceci nginx répond en HTML : le frontend (qui lit `error.message`, cf. `messageErreurHttp`) ne peut afficher aucun message clair sur un refus généré par nginx lui-même (jamais transmis au backend) | 7ᵉ requête de la ligne 3 : `grep -i content-type` + corps de la réponse | `Content-Type: application/json` + `"message":"Trop de tentatives. Réessayez dans une minute."` |
| 4 | Rate limit `/api/` (général) | `rate=120r/m; burst=20 nodelay;` | Abus/scraping sans gêner un usage normal (plus permissif que #3) | 30 requêtes **concurrentes** vers une route `/api/` non listée | ~21-22 passent, le reste `429` |
| 5 | `server_tokens off` | — | Ne révèle pas la version nginx (recherche de CVE ciblée) | `curl -sk -D - -o /dev/null https://localhost/ \| grep ^Server` | `Server: nginx` (pas de numéro de version) |
| 6 | `X-Content-Type-Options` | `add_header X-Content-Type-Options nosniff` | Empêche le navigateur de réinterpréter un fichier comme script | idem, `grep -i x-content-type-options` | présent sur toute réponse |
| 7 | `X-Frame-Options` | `add_header X-Frame-Options DENY` | Clickjacking (site chargé dans une iframe étrangère) | `grep -i x-frame-options` | `DENY` |
| 8 | `Referrer-Policy` | `strict-origin-when-cross-origin` | Ne fuite pas l'URL complète vers un tiers (ex. tuiles OSM) | `grep -i referrer-policy` | présent |
| 9 | `Content-Security-Policy` | voir `en-tetes-securite.conf` | Filet de sécurité si un XSS passait les autres protections | `grep -i content-security-policy` + vérification manuelle (§ CSP) | présent, app fonctionnelle |
| 10 | Fichiers cachés refusés | `location ~ /\. { deny all; }` | Fuite de `.env`/`.git` si jamais présents dans l'image | `curl -sk -o /dev/null -w "%{http_code}" https://localhost/.env` | `404` |
| 11 | `/actuator` refusé sauf `/actuator/health` | `location = /actuator/health {...}` + `location ^~ /actuator { deny all; }` | Fuite d'informations internes (beans, config, env) | `curl .../actuator/health` puis `curl .../actuator` | `200` puis `404` |
| 12 | Swagger refusé | `location ^~ /swagger-ui { deny all; }` | Surface d'API exposée publiquement en production | `curl -sk -o /dev/null -w "%{http_code}" https://localhost/swagger-ui/index.html` | `404` |
| 13 | `client_max_body_size` | `client_max_body_size 1m;` | Épuisement de ressources par un corps de requête volumineux | POST de 2 Mo vers `/api/auth/login` | `413` |
| 14 | Timeouts backend | `proxy_connect_timeout/send_timeout/read_timeout` | Un backend lent/bloqué ne doit pas retenir un worker nginx indéfiniment | inspection de configuration (pas de backend volontairement lent dans ce projet) | valeurs présentes dans `nginx -T` |
| 15 | gzip | `gzip on; gzip_types ...;` | Réduit la bande passante/temps de chargement | `curl -sk -H "Accept-Encoding: gzip" -D - -o /dev/null https://localhost/<bundle>.js \| grep -i content-encoding` | `gzip` |
| 16 | Cache immutable (assets versionnés) | `location ~* \.(js\|css\|...)$ { add_header Cache-Control "public, max-age=31536000, immutable"; }` | Le navigateur ne revalide jamais un fichier dont le nom change à chaque build | `curl -sk -D - -o /dev/null https://localhost/<bundle réel>.js \| grep -i cache-control` | `public, max-age=31536000, immutable` |
| 17 | `no-cache` sur `index.html` | `location = /index.html { add_header Cache-Control no-cache; }` | Un `index.html` en cache pointerait vers des bundles d'un ancien déploiement | `curl -sk -D - -o /dev/null https://localhost/ \| grep -i cache-control` | `no-cache` |
| 18 | `proxy_cache` 30 s (carte publique) | `proxy_cache_path ...; proxy_cache cache_carte; proxy_cache_valid 200 30s;` + `proxy_ignore_headers Cache-Control` (voir § piège Spring Security) | Réduit la charge backend pour une route publique à fort trafic potentiel (carte visiteur) | 2 appels à `/api/vergers/public/carte`, `grep -i x-cache-status` | `MISS` puis `HIT` |
| 19 | HTTP/2 | `listen 443 ssl; http2 on;` | Multiplexage (performance) ; prérequis pour certaines optimisations navigateur | `echo \| openssl s_client -connect localhost:443 -alpn h2 -servername localhost 2>/dev/null \| grep -a "ALPN protocol"` | `ALPN protocol: h2` |
| 20 | Keepalive vers le backend | `upstream backend { ... keepalive 32; }` + `proxy_http_version 1.1; proxy_set_header Connection "";` | Évite de rouvrir une connexion TCP (+ TLS si Render) à chaque requête proxifiée | inspection : `docker exec ... cat /etc/nginx/conf.d/global.conf \| grep keepalive` (pas observable depuis l'extérieur du conteneur sans capture réseau) | `keepalive 32;` présent |

## Rafale vs force brute (`/api/auth/`)

```nginx
limit_req zone=zone_auth burst=5 nodelay;
```

Sans rafale, `rate=5r/m` est strict au sens propre : 1 requête toutes les 12 s, aucune
tolérance — un utilisateur qui se trompe une seule fois de mot de passe se retrouve bloqué
dès sa 2ᵉ tentative, ce qui n'a rien à voir avec de la force brute (des dizaines/centaines
d'essais rapprochés, par script). `burst=5 nodelay` absorbe une poignée de tentatives
humaines rapprochées en les traitant immédiatement (pas de file d'attente/délai, contrairement
à `burst=5` seul, qui espacerait les requêtes excédentaires au lieu de les laisser passer
tout de suite), tout en gardant la même limite à moyen terme pour un script qui enchaînerait
des centaines d'essais.

**Constaté empiriquement** (voir `scripts/verifier-nginx.sh`) : avec `burst=5 nodelay`, **6**
requêtes rapprochées passent (1 slot de débit nominal immédiatement disponible + 5 de
rafale), la 7ᵉ et les suivantes reçoivent `429` jusqu'à régénération d'un slot (~12 s).

## Corps d'erreur JSON sur 429/413 (pas seulement un en-tête de plus)

Par défaut, nginx répond en **HTML** sur les codes qu'il génère lui-même (429 via
`limit_req`, 413 via `client_max_body_size`) — jamais transmis au backend, donc jamais au
format `ErrorResponse` (`{ timestamp, status, error, message, details }`) qu'attend le
frontend (`messageErreurHttp` lit `error.message`). Sans correction, l'écran de connexion
affichait un message générique au lieu de « Trop de tentatives. Réessayez dans une minute. »
après un blocage par le rate limit — vérifié dans un vrai navigateur (Chrome, remplir le
formulaire de connexion et déclencher le rate limit).

```nginx
error_page 429 = @erreur_429;
location @erreur_429 {
    default_type application/json;
    return 429 '{"timestamp":"$time_iso8601","status":429,"error":"TOO_MANY_REQUESTS","message":"Trop de tentatives. Réessayez dans une minute.","details":[]}';
}
```

`error_page CODE = @nom;` (le `=` sans code de substitution) conserve le code d'origine dans
la réponse finale — seul le corps change. Même traitement pour 413
(`PAYLOAD_TOO_LARGE`). `emplacements-partages.conf.template` : un seul endroit, commun aux
deux modes.

## Piège nginx rencontré : `add_header` ne s'hérite pas

`add_header` déclaré au niveau `server` est perdu par toute `location` qui déclare elle-même
un `add_header` (ex. `/index.html` et les assets versionnés ajoutent `Cache-Control` ; la
carte publique ajoute `X-Cache-Status`) — nginx n'hérite alors **plus aucun** en-tête du
niveau parent pour cette réponse, pas seulement celui qui entre en conflit. Constaté
empiriquement (`curl` ne montrait aucun en-tête de sécurité sur ces trois routes) avant
d'être corrigé : `en-tetes-securite.conf` est réinclus explicitement dans ces trois
`location`, en plus du niveau `server`.

## Piège nginx rencontré : doublons d'en-têtes avec Spring Security

Spring Security pose déjà `X-Content-Type-Options`/`X-Frame-Options` par défaut sur **toute**
réponse du backend. Sans précaution, les routes proxifiées renvoyaient ces en-têtes en
double (celui du backend transmis tel quel + celui ajouté par nginx). Chaque `location` qui
fait un `proxy_pass` déclare donc `proxy_hide_header` pour ces deux en-têtes avant de les
réaffirmer elle-même — nginx reste la seule source faisant foi, de façon cohérente entre
réponses statiques et proxifiées.

## Piège nginx rencontré : le cache ne cachait rien

Spring Security pose aussi `Cache-Control: no-cache, no-store, max-age=0, must-revalidate`
sur **toute** réponse (politique générique de l'application, pas un choix délibéré pour la
carte publique). Par défaut, nginx respecte cet en-tête du backend et refuse de mettre en
cache malgré `proxy_cache_valid 200 30s;` — constaté empiriquement (`X-Cache-Status: MISS`
en boucle). `proxy_ignore_headers Cache-Control Expires;` sur cette seule location dit à
nginx de décider uniquement via `proxy_cache_valid`, sans changer l'en-tête réellement
renvoyé au client.

## Piège nginx rencontré : SNI envoyé vers le backend via un `upstream` nommé

```nginx
proxy_pass ${BACKEND_SCHEME}://backend;   # "backend" = nom de l'upstream, pas un hostname
proxy_ssl_server_name on;
proxy_ssl_name ${BACKEND_HOST};            # sans cette ligne : 502 systématique en mode Render
```

`proxy_ssl_server_name on;` envoie en SNI la valeur de `$proxy_host` — qui vaut le **nom
littéral écrit dans `proxy_pass`** (ici `backend`, le nom du bloc `upstream` de
`global.conf.template`), pas l'adresse réelle `${BACKEND_HOST}:${BACKEND_PORT}` qu'il
contient. En mode Render, ça envoyait donc le SNI `backend` à l'edge Render (routage par SNI
sur `*.onrender.com`), qui ne reconnaît pas ce nom → handshake TLS cassé → `502 Bad Gateway`
sur toute route proxifiée, y compris `/api/auth/login` (symptôme constaté : connexion
impossible avec un 502, alors que le backend était bien `Live` sur Render). `proxy_ssl_name`
force le SNI réel indépendamment du nom de l'`upstream`, sans renoncer à celui-ci ni à
`keepalive` (point #20). En mode local (`BACKEND_SCHEME=http`), cette directive est inerte :
aucun TLS n'est négocié vers `backend:8083`.

**Limite connue, assumée** : `${BACKEND_HOST}`/`${BACKEND_PORT}` ne sont résolus par nginx
qu'**une seule fois**, au démarrage du conteneur (`envsubst` à l'entrypoint, résolution DNS de
l'adresse de l'`upstream` ensuite mise en cache par nginx pour la durée de son process). Si
l'IP derrière l'edge Render change après coup (rotation d'infrastructure côté Render), le
backend reste joignable par son hostname mais le `502` peut réapparaître côté frontend tant
que nginx n'a pas refait cette résolution. **Solution immédiate** : redémarrer (`Restart`)
le service `oliveconnect-frontend` sur le Dashboard Render — nginx redémarre et resout
`BACKEND_HOST` à nouveau. Solution plus robuste mais non retenue ici : `resolver` + variable
dans `proxy_pass` (force une résolution DNS périodique au lieu d'un `upstream` statique), au
prix du `keepalive` vers le backend (point #20) — un `upstream` est nécessaire pour `keepalive`,
un `proxy_pass` basé sur une variable résolue dynamiquement ne le permet pas.

## IP réelle derrière Render (mode `render` uniquement)

```nginx
set_real_ip_from 0.0.0.0/0;
real_ip_header X-Forwarded-For;
real_ip_recursive off;
```

En mode `render`, toutes les requêtes arrivent depuis le proxy Render — sans ceci,
`limit_req` sur `$binary_remote_addr` limiterait *tous* les visiteurs ensemble (une seule
IP source), pas chacun individuellement.

- **`0.0.0.0/0` plutôt qu'une plage Render précise** : recherche faite sur
  `render.com/docs/web-services.md` et l'index `llms.txt` — Render ne publie pas de plages
  d'IP dédiées pour ses proxys. Faire confiance à `X-Forwarded-For` sans restriction de
  plage source est néanmoins sûr **ici précisément** : un service web Render n'est
  joignable que via le proxy Render (aucun accès direct au conteneur en contournant son
  edge, par construction de la plateforme). Ce choix serait dangereux sur un serveur exposé
  directement à Internet, où un client pourrait forger cet en-tête lui-même.
- **`real_ip_recursive off`** (valeur par défaut, explicitée pour ne pas dépendre d'un défaut
  implicite) : avec `0.0.0.0/0` en confiance, `real_ip_recursive on` prendrait la **première**
  adresse de `X-Forwarded-For` — qu'un client peut lui-même falsifier (en préfixant l'en-tête
  avec une IP de son choix avant qu'il n'atteigne Render) pour se faire passer pour une IP
  différente à chaque requête et contourner le rate limiting. Avec `off`, nginx prend la
  **dernière** adresse de l'en-tête : celle ajoutée par le proxy Render lui-même, que le
  client ne peut pas falsifier.

En mode `local`, aucune de ces directives : nginx voit directement l'IP du navigateur,
aucun proxy intermédiaire à démêler.

## HSTS : pourquoi un `max-age` court en local

```nginx
# mode local
set $hsts_value "max-age=300";
# mode render
set $hsts_value "max-age=31536000; includeSubDomains";
```

Un `max-age` long sur `localhost` forcerait le navigateur à exiger HTTPS pour **tout**
`localhost` pendant des mois — y compris `ng serve` sur `:4200` ou un accès direct au
backend sur `:8083` — cassant l'environnement de développement bien après ce test, et de
façon peu évidente à diagnostiquer (le navigateur refuse silencieusement le HTTP, sans
message d'erreur explicite côté serveur). 5 minutes suffisent à démontrer la directive sans
ce risque. En mode Render, Render termine le TLS en amont : le navigateur voit bien du HTTPS
de bout en bout, un `max-age` long est donc approprié comme pour un déploiement classique.

## CSP — Leaflet, Google Fonts, OpenStreetMap, et ce qui a été corrigé dans Angular

```
default-src 'self';
script-src 'self';
style-src 'self' 'unsafe-inline' https://fonts.googleapis.com;
font-src 'self' https://fonts.gstatic.com;
img-src 'self' data: https://*.tile.openstreetmap.org;
connect-src 'self';
object-src 'none'; base-uri 'self'; frame-ancestors 'none';
```

- `style-src 'unsafe-inline'` : Leaflet positionne ses marqueurs via `element.style.transform`
  en JavaScript — compte comme « style inline » pour la CSP (pas de nonce/hash possible pour
  une valeur générée dynamiquement à chaque déplacement de carte). Risque accepté et
  volontairement **limité à `style-src`**, jamais `script-src`.
- `font-src`/`style-src` Google Fonts : `index.html` charge les polices Inter/Playfair
  Display via `fonts.googleapis.com` (feuille de style) et `fonts.gstatic.com` (fichiers
  `.woff2`).
- `img-src ... https://*.tile.openstreetmap.org` : tuiles de la carte (`carte-vergers.ts`).
- **Correction côté Angular, pas CSP affaiblie** : `ng build` inlinait par défaut un
  `<script>` dans `index.html` (bascule de `styles-*.css` depuis `media="print"` vers
  `media="all"` une fois la page chargée — mécanisme de CSS critique de Beasties). Ce
  `<script>` inline aurait été bloqué par un `script-src 'self'` strict, et sans lui la
  feuille de style complète ne s'applique jamais à l'écran (reste en `media="print"`) —
  l'app se serait affichée sans styles. Plutôt qu'ajouter `'unsafe-inline'` à `script-src`
  (affaiblissement bien plus risqué que sur `style-src`), corrigé à la source dans
  `frontend/angular.json` : `optimization.styles.inlineCritical: false`. Vérifié sur
  l'`index.html` réellement produit par `ng build` après correction : ni `media="print"`, ni
  `<script>` de bascule.

### Vérification manuelle obligatoire (non automatisable par `curl`)

Une CSP qui bloque une ressource ne se manifeste que dans la **console du navigateur**, pas
dans les en-têtes HTTP eux-mêmes — `scripts/verifier-nginx.sh` ne peut donc pas le détecter.
À faire une fois manuellement après tout changement de CSP ou de dépendance frontend :

1. Ouvrir `https://localhost/` (accepter l'exception de certificat auto-signé).
2. Parcourir : carte des vergers, connexion, tableau de bord.
3. Ouvrir la console (F12) et confirmer l'absence de toute ligne contenant
   « Content Security Policy » ou « Refused to ... ».

## Sécurité de la démo : rate limit `/api/auth/` et présentation en direct

Le test du point #3 ci-dessus consomme volontairement le seau de la zone `zone_auth`
(5 requêtes/min/IP + `burst=5 nodelay`, soit 6 requêtes immédiates avant blocage — voir
§ Rafale vs force brute). `scripts/verifier-nginx.sh` limite ce test à 7 requêtes (une seule
au-delà du débit+rafale autorisés, pas plus) pour ne pas creuser un trou inutilement
profond, puis **attend ~15 s** avant de continuer — affiché à l'écran (« Attente de 15 s
pour ne pas bloquer une connexion juste après la démo... »), le temps qu'au moins un nouveau
slot se régénère.

**Pour une présentation en direct** : si une connexion légitime (jury, démonstration) doit
suivre immédiatement ce test, prévoir ces ~15 s d'attente, ou exécuter le test du rate limit
en tout dernier dans l'enchaînement de la démo plutôt qu'avant une tentative de connexion.

## Ordre de la démonstration

Deux scripts sollicitent `/api/auth/` (`seed-demo-locale.sh` pour créer les comptes de démo,
`verifier-nginx.sh`/`.ps1` qui épuise volontairement le seau pour prouver le rate limit, voir
ci-dessus) — chacun laisse la zone `zone_auth` dans un état consommé à sa fin. Enchaîner
directement sur une connexion live (jury, démonstration) risquerait un `429` immédiat et
déroutant. Ordre recommandé :

1. `docker compose up -d` (si pas déjà fait).
2. `./scripts/seed-demo-locale.sh` (comptes + vergers de démo, import déclenché en dernière
   étape — voir `docs/deployment/donnees-demo.md`).
3. **Attendre 1 minute.**
4. `./scripts/verifier-nginx.sh` (ou `.ps1`) — preuve de chaque mesure du tableau ci-dessus.
5. **Attendre 1 minute.**
6. Se connecter (`agriculteur1@oliveconnect.tn` / `DemoAgri2026!`, ou l'admin) et présenter
   l'application : la zone `zone_auth` est alors entièrement reconstituée, aucun risque de
   `429` surprise devant le jury.

## Spécificités Render (bonus)

| Différence | Local | Render |
|---|---|---|
| `TLS_MODE` | `local` | `render` |
| Terminaison TLS | nginx (certificat auto-signé) | Render (edge) |
| Redirection 80→443 | oui | non (un seul port `${PORT}`, redondant) |
| HSTS | `max-age=300` | `max-age=31536000; includeSubDomains` |
| IP réelle | directe (pas de proxy) | `X-Forwarded-For` + `real_ip_recursive off` |
| Cible backend | `backend:8083` (réseau Docker Compose) | URL publique du backend (`RENDER_EXTERNAL_HOSTNAME`, plan gratuit — voir `docs/deployment/render.md`) |

Toutes les autres mesures du tableau ci-dessus (rate limit, en-têtes, cache, gzip, HTTP/2,
blocages) sont **identiques** dans les deux modes : un seul fichier
(`emplacements-partages.conf.template`) les définit, inclus par les deux gabarits de bloc
serveur.
