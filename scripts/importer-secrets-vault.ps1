# Importe dans Vault (secret/erp) les secrets du fichier .env, ignore par Git.
# Le contenu de Vault est remplace : le fichier .env fait foi. Aucune valeur n'est affichee.
#
#   .\scripts\importer-secrets-vault.ps1
#
# Relancer ensuite le backend : il ne lit Vault qu'au demarrage.
param([string]$Fichier = (Join-Path $PSScriptRoot '..\.env'))
$ErrorActionPreference = 'Stop'
$vault = 'http://localhost:8200'

if (-not (Test-Path $Fichier)) { throw "Fichier introuvable : $Fichier" }
$secrets = @{}
foreach ($ligne in Get-Content $Fichier -Encoding UTF8) {
    $ligne = $ligne.Trim()
    $i = $ligne.IndexOf('=')
    if ($ligne.StartsWith('#') -or $i -le 0) { continue }
    $valeur = $ligne.Substring($i + 1).Trim()
    if ($valeur.Length -ge 2 -and $valeur[0] -eq $valeur[-1] -and $valeur[0] -in '"', "'") {
        $valeur = $valeur.Substring(1, $valeur.Length - 2)
    }
    # Une valeur vide ecraserait le reglage par defaut du backend.
    if ($valeur) { $secrets[$ligne.Substring(0, $i).Trim()] = $valeur }
}
if ($secrets.Count -eq 0) { throw "Aucun secret dans $Fichier" }

$jeton = $env:VAULT_ADMIN_TOKEN
if (-not $jeton) {
    $ligne = (docker inspect sodepa-vault --format '{{json .Config.Env}}' | ConvertFrom-Json) |
        Where-Object { $_ -like 'VAULT_DEV_ROOT_TOKEN_ID=*' }
    if (-not $ligne) { throw 'Le conteneur sodepa-vault est introuvable : lancez docker compose up -d.' }
    $jeton = ($ligne -split '=', 2)[1]
}
$corps = [Text.Encoding]::UTF8.GetBytes((@{ data = $secrets } | ConvertTo-Json))
Invoke-RestMethod -Method Post "$vault/v1/secret/data/erp" -Headers @{ 'X-Vault-Token' = $jeton } `
    -ContentType 'application/json; charset=utf-8' -Body $corps | Out-Null
Write-Host "$($secrets.Count) secrets importes dans Vault (secret/erp) : $(($secrets.Keys | Sort-Object) -join ', ')"
