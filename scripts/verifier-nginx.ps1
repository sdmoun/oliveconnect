# verifier-nginx.ps1 — équivalent PowerShell de verifier-nginx.sh (voir ce fichier et
# docs/deployment/serveur-web.md pour le détail de chaque mesure). Mêmes assertions HTTP
# (curl.exe, pas l'alias PowerShell Invoke-WebRequest) pour un comportement identique.
# Usage : .\scripts\verifier-nginx.ps1   (depuis la racine du projet, pile docker compose démarrée)

$ErrorActionPreference = "Continue"
# Les corps JSON 429/413 contiennent des accents (message en français) : sans ceci, la
# console PowerShell 5.1 (codepage par defaut, pas UTF-8) les affiche mal (mojibake) —
# purement cosmetique (les tests eux-memes comparent du texte, pas l'affichage), corrige
# quand meme pour un rapport lisible.
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$BaseUrl = if ($env:BASE_URL) { $env:BASE_URL } else { "https://localhost" }
$Script:Ok = 0
$Script:Echec = 0

function Rapporter-Ok([string]$Libelle) {
    $Script:Ok++
    Write-Host ("[OK]     {0}" -f $Libelle)
}

function Rapporter-Echec([string]$Libelle, [string]$Detail) {
    $Script:Echec++
    Write-Host ("[ECHEC]  {0} ({1})" -f $Libelle, $Detail)
}

function Verifier-Code([string]$Libelle, [string]$Attendu, [string]$Obtenu) {
    if ($Obtenu -eq $Attendu) { Rapporter-Ok $Libelle }
    else { Rapporter-Echec $Libelle ("attendu $Attendu, obtenu $Obtenu") }
}

Write-Host "=== Verification de la configuration Nginx (docs/deployment/serveur-web.md) ==="
Write-Host "Cible : $BaseUrl"
Write-Host ""

# --- 1. Redirection HTTP -> HTTPS ---
$rep = & curl.exe -s -o NUL -w "%{http_code} %{redirect_url}" --max-redirs 0 "http://localhost/"
$parts = $rep -split " ", 2
$code = $parts[0]
$loc = $parts[1]
if ($code -eq "301" -and $loc -like "https://*") {
    Rapporter-Ok "1. Redirection 80 -> 443 (301 vers $loc)"
} else {
    Rapporter-Echec "1. Redirection 80 -> 443" "code=$code location=$loc"
}

# --- 2. HSTS ---
$entetes = & curl.exe -sk -D - -o NUL "$BaseUrl/"
$hsts = $entetes | Select-String -Pattern "^strict-transport-security:" -CaseSensitive:$false
if ($hsts) { Rapporter-Ok "2. HSTS present ($hsts)" }
else { Rapporter-Echec "2. HSTS present" "en-tete absent" }

# --- 3. Rate limit /api/auth/ : burst=5 nodelay -> 6 requetes passent, la 7e est 429 ---
# (limite a 7 requetes au total, voir docs/deployment/serveur-web.md section Securite de la demo)
Write-Host ""
Write-Host "3. Rate limit /api/auth/ (5 req/min/IP, burst=5 nodelay) :"
# Corps JSON ecrit dans un fichier temporaire (--data-binary @fichier) plutot que passe en
# ligne de commande : PowerShell 5.1 echappe mal les guillemets doubles imbriques transmis a
# un executable natif (curl.exe) via une chaine -d, quelle que soit la combinaison de
# guillemets/backticks essayee — un fichier evite completement le probleme.
$tmpAuthBody = Join-Path $env:TEMP "verifier-nginx-auth-body.json"
Set-Content -Path $tmpAuthBody -Value '{"email":"verifier-nginx@test.invalid","motDePasse":"x"}' -NoNewline -Encoding utf8
$rafaleRespectee = $true
$septEst429 = $false
$tmpHdr429 = Join-Path $env:TEMP "verifier-nginx-429-headers.txt"
$tmpBody429 = Join-Path $env:TEMP "verifier-nginx-429-body.json"
for ($i = 1; $i -le 7; $i++) {
    if ($i -lt 7) {
        $c = & curl.exe -sk -o NUL -w "%{http_code}" -X POST -H "Content-Type: application/json" `
            --data-binary "@$tmpAuthBody" "$BaseUrl/api/auth/login"
        if ($c -eq "429") { $rafaleRespectee = $false }
    } else {
        # 7e requete : on capture aussi les en-tetes/corps pour la preuve #3bis (JSON).
        $c = & curl.exe -sk -D $tmpHdr429 -o $tmpBody429 -w "%{http_code}" -X POST -H "Content-Type: application/json" `
            --data-binary "@$tmpAuthBody" "$BaseUrl/api/auth/login"
        if ($c -eq "429") { $septEst429 = $true }
    }
    Write-Host "   requete $i`: $c"
}
Remove-Item -Force $tmpAuthBody -ErrorAction SilentlyContinue
if ($rafaleRespectee -and $septEst429) {
    Rapporter-Ok "3. Rate limit /api/auth/ (6 premieres passent, 7e = 429)"
} else {
    Rapporter-Echec "3. Rate limit /api/auth/" "rafale respectee=$rafaleRespectee (attendu true), 7e=429 observe=$septEst429 (attendu true)"
}

# --- 3bis. Corps JSON sur le 429 (pas du HTML) ---
$ct429 = Get-Content $tmpHdr429 -ErrorAction SilentlyContinue | Select-String -Pattern "^content-type:" -CaseSensitive:$false
$body429 = Get-Content $tmpBody429 -Raw -Encoding UTF8 -ErrorAction SilentlyContinue
Remove-Item -Force $tmpHdr429, $tmpBody429 -ErrorAction SilentlyContinue
if (($ct429 -match "application/json") -and ($body429 -match '"message"')) {
    Rapporter-Ok "3bis. Corps JSON sur 429 ($ct429, $body429)"
} else {
    Rapporter-Echec "3bis. Corps JSON sur 429" "content-type=$ct429 corps=$body429"
}

Write-Host "   Attente de 15 s pour ne pas bloquer une connexion juste apres ce test (voir docs/deployment/serveur-web.md section Securite de la demo)..."
Start-Sleep -Seconds 15

# --- 4. Rate limit /api/ general (30 requetes concurrentes) ---
Write-Host ""
Write-Host "4. Rate limit /api/ general (120 req/min/IP, plus permissif) :"
$jobs = 1..30 | ForEach-Object {
    Start-Job -ScriptBlock {
        param($url)
        & curl.exe -sk -o NUL -w "%{http_code}" "$url/api/vergers"
    } -ArgumentList $BaseUrl
}
$codes = $jobs | Wait-Job | Receive-Job
$jobs | Remove-Job
$nb429 = ($codes | Where-Object { $_ -eq "429" }).Count
$nbAutre = ($codes | Where-Object { $_ -ne "429" }).Count
Write-Host "   $nbAutre requetes passees, $nb429 rejetees (429)"
if ($nb429 -gt 0 -and $nbAutre -gt 0) {
    Rapporter-Ok "4. Rate limit /api/ general (limite atteinte sans tout bloquer)"
} else {
    Rapporter-Echec "4. Rate limit /api/ general" "$nbAutre passees, $nb429 rejetees (attendu : les deux > 0)"
}

# --- 5-9. En-tetes ---
Write-Host ""
$serveur = ($entetes | Select-String -Pattern "^server:" -CaseSensitive:$false).ToString()
if ($serveur -and ($serveur -notmatch "/")) {
    Rapporter-Ok "5. server_tokens off ($serveur, pas de numero de version)"
} else {
    Rapporter-Echec "5. server_tokens off" "$serveur"
}

function Verifier-Entete([string]$Nom, [string]$Motif, [string]$Libelle) {
    $ligne = $entetes | Select-String -Pattern "^${Nom}:.*${Motif}" -CaseSensitive:$false
    if ($ligne) { Rapporter-Ok $Libelle }
    else { Rapporter-Echec $Libelle "en-tete $Nom absent ou incorrect" }
}
Verifier-Entete "X-Content-Type-Options" "nosniff" "6. X-Content-Type-Options"
Verifier-Entete "X-Frame-Options" "DENY" "7. X-Frame-Options"
Verifier-Entete "Referrer-Policy" "strict-origin-when-cross-origin" "8. Referrer-Policy"
Verifier-Entete "Content-Security-Policy" "default-src" "9. Content-Security-Policy"

# --- 10. Fichiers caches refuses ---
$code = & curl.exe -sk -o NUL -w "%{http_code}" "$BaseUrl/.env"
Verifier-Code "10. Fichiers caches refuses (/.env)" "404" $code

# --- 11. /actuator/health autorise, /actuator refuse ---
$code = & curl.exe -sk -o NUL -w "%{http_code}" "$BaseUrl/actuator/health"
Verifier-Code "11a. /actuator/health accessible" "200" $code
$code = & curl.exe -sk -o NUL -w "%{http_code}" "$BaseUrl/actuator"
Verifier-Code "11b. /actuator (general) refuse" "404" $code

# --- 12. Swagger refuse ---
$code = & curl.exe -sk -o NUL -w "%{http_code}" "$BaseUrl/swagger-ui/index.html"
Verifier-Code "12. Swagger refuse" "404" $code

# --- 13. client_max_body_size (+ corps JSON sur le 413, meme piege que le 429 — voir #3bis) ---
$tmpBody = Join-Path $env:TEMP "verifier-nginx-corps-2mo.bin"
$bytes = New-Object byte[] (2MB)
[System.IO.File]::WriteAllBytes($tmpBody, $bytes)
$tmpHdr413 = Join-Path $env:TEMP "verifier-nginx-413-headers.txt"
$tmpBody413 = Join-Path $env:TEMP "verifier-nginx-413-body.json"
$code = & curl.exe -sk -X POST -D $tmpHdr413 -o $tmpBody413 -w "%{http_code}" --data-binary "@$tmpBody" "$BaseUrl/api/auth/login"
Remove-Item -Force $tmpBody -ErrorAction SilentlyContinue
Verifier-Code "13. client_max_body_size (corps de 2 Mo)" "413" $code
$ct413 = Get-Content $tmpHdr413 -ErrorAction SilentlyContinue | Select-String -Pattern "^content-type:" -CaseSensitive:$false
$body413 = Get-Content $tmpBody413 -Raw -Encoding UTF8 -ErrorAction SilentlyContinue
Remove-Item -Force $tmpHdr413, $tmpBody413 -ErrorAction SilentlyContinue
if (($ct413 -match "application/json") -and ($body413 -match '"message"')) {
    Rapporter-Ok "13bis. Corps JSON sur 413 ($ct413, $body413)"
} else {
    Rapporter-Echec "13bis. Corps JSON sur 413" "content-type=$ct413 corps=$body413"
}

# --- 14. Timeouts (inspection de configuration) ---
$container = (& docker compose ps -q frontend 2>$null)
if ($container) {
    $conf = & docker exec $container sh -c "nginx -T 2>/dev/null | grep proxy_connect_timeout" 2>$null
    if ($conf) { Rapporter-Ok "14. Timeouts backend configures (proxy_connect/send/read_timeout)" }
    else { Rapporter-Echec "14. Timeouts backend configures" "directive absente de la configuration rendue" }
} else {
    Rapporter-Echec "14. Timeouts backend configures" "conteneur frontend introuvable (docker compose demarre ?)"
}

# --- 15. gzip ---
$indexBody = & curl.exe -sk "$BaseUrl/"
$jsMatch = [regex]::Match($indexBody, "main-[A-Za-z0-9]+\.js")
if ($jsMatch.Success) {
    $jsFichier = $jsMatch.Value
    $enc = & curl.exe -sk -H "Accept-Encoding: gzip" -D - -o NUL "$BaseUrl/$jsFichier" | Select-String -Pattern "^content-encoding:" -CaseSensitive:$false
    if ($enc -match "gzip") { Rapporter-Ok "15. gzip actif ($jsFichier)" }
    else { Rapporter-Echec "15. gzip actif" "Content-Encoding absent ou different de gzip" }
} else {
    $jsFichier = $null
    Rapporter-Echec "15. gzip actif" "impossible de trouver le bundle JS principal dans index.html"
}

# --- 16. Cache-Control immutable (asset versionne reel) ---
if ($jsFichier) {
    $cc = & curl.exe -sk -D - -o NUL "$BaseUrl/$jsFichier" | Select-String -Pattern "^cache-control:" -CaseSensitive:$false
    if ($cc -match "immutable") { Rapporter-Ok "16. Cache-Control immutable ($jsFichier)" }
    else { Rapporter-Echec "16. Cache-Control immutable" "$cc" }
} else {
    Rapporter-Echec "16. Cache-Control immutable" "bundle JS introuvable"
}

# --- 17. Cache-Control no-cache (index.html) ---
$cc = & curl.exe -sk -D - -o NUL "$BaseUrl/" | Select-String -Pattern "^cache-control:" -CaseSensitive:$false
if ($cc -match "no-cache") { Rapporter-Ok "17. Cache-Control no-cache (index.html)" }
else { Rapporter-Echec "17. Cache-Control no-cache (index.html)" "$cc" }

# --- 18. proxy_cache carte publique (MISS/EXPIRED puis HIT) ---
$c1 = (& curl.exe -sk -D - -o NUL "$BaseUrl/api/vergers/public/carte" | Select-String -Pattern "^x-cache-status:" -CaseSensitive:$false)
$c2 = (& curl.exe -sk -D - -o NUL "$BaseUrl/api/vergers/public/carte" | Select-String -Pattern "^x-cache-status:" -CaseSensitive:$false)
if (($c1 -match "MISS|EXPIRED") -and ($c2 -match "HIT")) {
    Rapporter-Ok "18. proxy_cache carte publique ($c1 puis $c2)"
} else {
    Rapporter-Echec "18. proxy_cache carte publique" "$c1 / $c2 (attendu MISS ou EXPIRED puis HIT)"
}

# --- 19. HTTP/2 (ALPN) ---
# openssl n'est pas forcement sur le PATH PowerShell meme s'il est installe (fourni par Git
# for Windows, sous usr/bin, ajoute au PATH de Git Bash mais pas toujours a celui de PowerShell).
$opensslExe = $null
$cmd = Get-Command openssl -ErrorAction SilentlyContinue
if ($cmd) { $opensslExe = $cmd.Source }
elseif (Test-Path "C:\Program Files\Git\usr\bin\openssl.exe") { $opensslExe = "C:\Program Files\Git\usr\bin\openssl.exe" }

if ($opensslExe) {
    $alpn = "" | & $opensslExe s_client -connect localhost:443 -alpn h2 -servername localhost 2>$null | Select-String -Pattern "ALPN protocol"
    if ($alpn -match "h2") { Rapporter-Ok "19. HTTP/2 negocie ($alpn)" }
    else { Rapporter-Echec "19. HTTP/2 negocie" "$alpn" }
} else {
    Rapporter-Echec "19. HTTP/2 negocie" "openssl introuvable (PATH ni C:\Program Files\Git\usr\bin), impossible de verifier"
}

# --- 20. Keepalive vers le backend (inspection de configuration) ---
if ($container) {
    $ka = & docker exec $container sh -c "grep 'keepalive 32' /etc/nginx/conf.d/global.conf 2>/dev/null"
    if ($ka) { Rapporter-Ok "20. Keepalive vers le backend configure" }
    else { Rapporter-Echec "20. Keepalive vers le backend configure" "directive absente de la configuration rendue" }
} else {
    Rapporter-Echec "20. Keepalive vers le backend configure" "conteneur frontend introuvable"
}

Write-Host ""
Write-Host ("=== Resume : {0} OK, {1} ECHEC ===" -f $Script:Ok, $Script:Echec)
if ($Script:Echec -gt 0) { exit 1 } else { exit 0 }
