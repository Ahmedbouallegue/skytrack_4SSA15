# Demo de l'atelier "Communication synchrone" (OpenFeign) sur la stack Docker de SkyTrack.
#
# Prerequis : a la racine du depot,
#   docker compose --env-file .env.keycloak.local up -d --build
#
# Lancement (depuis la racine du depot) :
#   powershell -ExecutionPolicy Bypass -File Backend/forecast-service/demo/demo-openfeign.ps1
#
# Tout passe par l'API Gateway (port 8080) avec un vrai token Keycloak (realm skytrack).
# Le Forecast Service appelle Location et IoT par OpenFeign (noms Eureka) en transmettant le token.

param(
    [string]$Gateway = 'http://localhost:8080',
    [string]$Keycloak = 'http://localhost:8089',
    [string]$EnvFile = '.env.keycloak.local'
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path $EnvFile)) { throw "Fichier $EnvFile introuvable : lancer le script depuis la racine du depot." }
$envValues = @{}
Get-Content $EnvFile | ForEach-Object { if ($_ -match '^\s*([A-Z_]+)=(.*)$') { $envValues[$Matches[1]] = $Matches[2] } }

function Get-Token([string]$User, [string]$Password) {
    $body = @{ grant_type = 'password'; client_id = 'analytics-preferences-service'
               client_secret = $envValues['SKYTRACK_ANALYTICS_CLIENT_SECRET']; username = $User; password = $Password }
    (Invoke-RestMethod -Method Post "$Keycloak/realms/skytrack/protocol/openid-connect/token" -Body $body).access_token
}

function Invoke-Api([string]$Method, [string]$Path, [string]$Token, $Body) {
    $headers = @{}
    if ($Token) { $headers.Authorization = "Bearer $Token" }
    $json = $null
    if ($null -ne $Body) { $json = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 5 -Compress)) }
    try {
        $r = Invoke-WebRequest -UseBasicParsing -Method $Method -Uri "$Gateway$Path" -Headers $headers `
            -ContentType 'application/json; charset=utf-8' -Body $json
        return [pscustomobject]@{ Status = [int]$r.StatusCode; Body = $r.Content }
    } catch {
        $resp = $_.Exception.Response
        if (-not $resp) { throw }
        $text = ''
        try { $text = (New-Object IO.StreamReader($resp.GetResponseStream())).ReadToEnd() } catch { }
        return [pscustomobject]@{ Status = [int]$resp.StatusCode; Body = $text }
    }
}

function Show([string]$Label, [int]$Expected, $Result) {
    $ok = $Result.Status -eq $Expected
    $color = 'Red'; if ($ok) { $color = 'Green' }
    Write-Host ("{0,-62} attendu {1}  obtenu {2}" -f $Label, $Expected, $Result.Status) -ForegroundColor $color
    if ($Result.Body -and $Result.Status -ge 400) { Write-Host ("    " + $Result.Body) -ForegroundColor DarkGray }
    return $ok
}

Write-Host "`n=== Tokens Keycloak (realm skytrack) ===" -ForegroundColor Cyan
$admin = Get-Token 'skytrack-admin' $envValues['SKYTRACK_DEMO_ADMIN_PASSWORD']
$user = Get-Token 'skytrack-user' $envValues['SKYTRACK_DEMO_USER_PASSWORD']
Write-Host "skytrack-admin (ADMIN) et skytrack-user (USER) : tokens obtenus"

Write-Host "`n=== Donnees de test ===" -ForegroundColor Cyan
$cities = (Invoke-Api GET '/api/cities' $admin $null).Body | ConvertFrom-Json
if (-not $cities -or @($cities).Count -eq 0) { throw 'Aucune ville dans le Location Service : en creer une avant la demo.' }
$city = @($cities)[0]
Write-Host "Ville utilisee : $($city.id) ($($city.name))"
$null = Invoke-Api POST '/api/stations' $admin @{ id = 'demo-active'; name = 'Station demo (active)' }
$null = Invoke-Api POST '/api/stations/demo-active/measurements' $admin @{ temperature = 21.5; humidity = 55.0; rainfall = 0.0 }
$null = Invoke-Api POST '/api/stations' $admin @{ id = 'demo-vide'; name = 'Station demo (sans mesure)' }
Write-Host "Stations IoT : demo-active (une mesure recente), demo-vide (aucune mesure)"

# Date unique a chaque lancement : la demo peut etre rejouee sans conflit
$date = (Get-Date).AddDays(30 + (Get-Random -Maximum 300)).ToString('yyyy-MM-dd')
function Forecast([long]$CityId, [string]$StationId) {
    $f = @{ cityId = $CityId; date = $date; summary = 'Ensoleille'
            weatherDetail = @{ temperature = 22.0; humidity = 55.0; windSpeed = 12.0; pressure = 1015.0 } }
    if ($StationId) { $f.stationId = $StationId }
    return $f
}

Write-Host "`n=== Scenarios ===" -ForegroundColor Cyan
$results = @()
$results += Show '0. Sans token' 401 (Invoke-Api GET '/api/forecasts' $null $null)
$results += Show '1. Role USER : creation refusee' 403 (Invoke-Api POST '/api/forecasts' $user (Forecast $city.id 'demo-active'))
$created = Invoke-Api POST '/api/forecasts' $admin (Forecast $city.id 'demo-active')
$results += Show '2. ADMIN : ville existante + station active (Location + IoT)' 201 $created
$results += Show '3. Meme ville, meme date' 409 (Invoke-Api POST '/api/forecasts' $admin (Forecast $city.id 'demo-active'))
$date2 = $date; $date = (Get-Date $date).AddDays(1).ToString('yyyy-MM-dd')
$results += Show '4. Station sans mesure depuis 24 h (IoT)' 409 (Invoke-Api POST '/api/forecasts' $admin (Forecast $city.id 'demo-vide'))
$results += Show '5a. Station inconnue (IoT 404)' 404 (Invoke-Api POST '/api/forecasts' $admin (Forecast $city.id 'station-inconnue'))
$results += Show '5b. Ville inconnue (Location 404)' 404 (Invoke-Api POST '/api/forecasts' $admin (Forecast 999999 $null))
$date = $date2

if ($created.Status -eq 201) {
    $id = ($created.Body | ConvertFrom-Json).id
    $details = Invoke-Api GET "/api/forecasts/$id/details" $user $null
    $results += Show '6. Details enrichis (2 appels Feign), role USER' 200 $details
    Write-Host ("    " + $details.Body) -ForegroundColor DarkGray
    $results += Show '7. Nettoyage : suppression (ADMIN)' 204 (Invoke-Api DELETE "/api/forecasts/$id" $admin $null)
}

$passed = @($results | Where-Object { $_ }).Count
Write-Host ("`n{0} / {1} scenarios conformes" -f $passed, $results.Count) -ForegroundColor Cyan
Write-Host "Logs Feign : docker compose logs forecast-service | Select-String -- '--->'"
Write-Host "Mode degrade : docker compose stop iot-sensor-service, puis relancer ce script (scenario 2 -> 503)"
