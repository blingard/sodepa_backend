# Demarre le backend en local : les secrets viennent de Vault, jamais de l'environnement.
#
# Le Vault de docker-compose tourne en memoire : il oublie tout a chaque arret.
# S'il est vide, ce script y importe le fichier .env (voir importer-secrets-vault.ps1).
#
#   .\scripts\demarrer-backend-vault.ps1             sans donnees de test
#   .\scripts\demarrer-backend-vault.ps1 -Peupler    ajoute les donnees de test (base vide seulement)
#
# Contrairement a run-backend.ps1, la base n'est JAMAIS purgee au demarrage.
param([switch]$Peupler)
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

$vault = 'http://localhost:8200'
$secrets = 'REDIS_PASSWORD', 'DB_USERNAME', 'DB_PASSWORD', 'RABBITMQ_USERNAME', 'RABBITMQ_PASSWORD',
    'KEYCLOAK_CLIENT_SECRET', 'KEYCLOAK_DEFAULT_PASSWORD', 'MINIO_ACCESS_KEY', 'MINIO_SECRET_KEY',
    'CLICKHOUSE_USERNAME', 'CLICKHOUSE_PASSWORD', 'GED_WOPI_TOKEN_SECRET'

# 1. Reglages non secrets seulement (.env.example).
foreach ($ligne in Get-Content .env.example) {
    $ligne = $ligne.Trim()
    $i = $ligne.IndexOf('=')
    if ($ligne.StartsWith('#') -or $i -le 0) { continue }
    $cle = $ligne.Substring(0, $i).Trim()
    if ($secrets -contains $cle) {
        Remove-Item "env:$cle" -ErrorAction SilentlyContinue
    } else {
        Set-Item "env:$cle" $ligne.Substring($i + 1).Trim()
    }
}

# 2. Vault : importer .env si le coffre est vide.
$ligne = (docker inspect sodepa-vault --format '{{json .Config.Env}}' | ConvertFrom-Json) |
    Where-Object { $_ -like 'VAULT_DEV_ROOT_TOKEN_ID=*' }
$admin = @{ 'X-Vault-Token' = ($ligne -split '=', 2)[1] }
$actuels = $null
try { $actuels = (Invoke-RestMethod "$vault/v1/secret/data/erp" -Headers $admin).data.data } catch {
    if ([int]$_.Exception.Response.StatusCode -ne 404) { throw }
}
if (-not $actuels) { & (Join-Path $PSScriptRoot 'importer-secrets-vault.ps1') }

# 3. Le backend ne recoit qu'un jeton en lecture seule, limite a ses secrets.
$politique = @{ policy = 'path "secret/data/erp" { capabilities = ["read"] }' } | ConvertTo-Json
Invoke-RestMethod -Method Put "$vault/v1/sys/policies/acl/erp-lecture" -Headers $admin -ContentType 'application/json' -Body $politique | Out-Null
$jeton = Invoke-RestMethod -Method Post "$vault/v1/auth/token/create" -Headers $admin -ContentType 'application/json' -Body (
    @{ policies = @('erp-lecture'); no_parent = $true; ttl = '24h' } | ConvertTo-Json)
$env:VAULT_URI = $vault
$env:VAULT_TOKEN = $jeton.auth.client_token

# 4. Demarrage.
$env:PROFILE = 'test'
$env:DB_DDL = 'update'
$env:SODEPA_PURGE_ON_STARTUP = 'false'
$env:SODEPA_SEED_ENABLED = "$([bool]$Peupler)".ToLower()
$ErrorActionPreference = 'Continue'
.\mvnw.cmd -o spring-boot:run '-Dspring-boot.run.profiles=test'
