#!/bin/sh
# Service vault-init de docker-compose : importe .env dans Vault (secret/erp).
# Le fichier .env fait foi ; les valeurs vides sont ignorees et rien n'est affiche.
set -eu

json=$(tr -d '\r' < /run/erp.env | awk '
    { sub(/^[ \t]+/, ""); sub(/[ \t]+$/, "") }
    /^#/ || !/^[A-Za-z_][A-Za-z0-9_]*[ \t]*=/ { next }
    {
        i = index($0, "="); k = substr($0, 1, i - 1); v = substr($0, i + 1)
        sub(/[ \t]+$/, "", k); sub(/^[ \t]+/, "", v)
        if (length(v) >= 2 && (v ~ /^".*"$/ || v ~ /^\047.*\047$/)) v = substr(v, 2, length(v) - 2)
        if (v == "") next
        gsub(/\\/, "\\\\", v); gsub(/"/, "\\\"", v)
        printf "%s\"%s\":\"%s\"", (n++ ? "," : ""), k, v
    }')
[ -n "$json" ] || { echo "Aucun secret dans .env" >&2; exit 1; }

printf '{%s}' "$json" | vault kv put -mount=secret erp - > /dev/null
echo "Secrets du fichier .env importes dans Vault (secret/erp)."

# Le backend n'utilise pas le jeton racine : le sien ne peut que lire ces secrets.
printf 'path "secret/data/erp" { capabilities = ["read"] }\n' | vault policy write erp-lecture - > /dev/null
vault token lookup erp-lecture-local > /dev/null 2>&1 \
    || vault token create -id=erp-lecture-local -policy=erp-lecture -orphan -ttl=768h > /dev/null
