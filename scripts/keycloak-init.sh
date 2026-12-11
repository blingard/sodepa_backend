#!/bin/bash
# Service keycloak-init de docker-compose : cree le realm et le client du backend.
# Relancable sans risque : cree ce qui manque, remet le secret du client sur celui
# de .env, ne touche ni aux comptes ni aux autres reglages d'un realm existant.
set -euo pipefail

: "${KEYCLOAK_CLIENT_SECRET:?absent du fichier .env}"
REALM=${KEYCLOAK_REALM:-sodepa}
CLIENT=${KEYCLOAK_CLIENT_ID:-sodepa}
export KC_CLI_PASSWORD=$KEYCLOAK_ADMIN_PASSWORD
kc() { local c=$1; shift; /opt/keycloak/bin/kcadm.sh "$c" "$@" --config /tmp/kcadm.config; }

# Keycloak met du temps a demarrer.
for i in $(seq 1 60); do
    kc config credentials --server "$KEYCLOAK_URL" --realm master --user "$KEYCLOAK_ADMIN" > /dev/null 2>&1 && break
    [ "$i" -lt 60 ] || { echo "Keycloak injoignable ou mot de passe administrateur refuse." >&2; exit 1; }
    sleep 3
done

if ! kc get "realms/$REALM" --fields realm > /dev/null 2>&1; then
    kc create realms -f - > /dev/null <<EOF
{ "realm": "$REALM", "displayName": "SODEPA", "enabled": true, "registrationAllowed": false,
  "bruteForceProtected": true, "internationalizationEnabled": true,
  "supportedLocales": ["fr", "en"], "defaultLocale": "fr",
  "accessTokenLifespan": 900, "ssoSessionIdleTimeout": 1800, "ssoSessionMaxLifespan": 36000 }
EOF
    echo "Realm $REALM cree."
fi

# USER_ID identifie la personne dans l'ERP : seul un administrateur peut l'ecrire.
kc update users/profile -r "$REALM" -s unmanagedAttributePolicy=ADMIN_EDIT > /dev/null

id_client() { kc get clients -r "$REALM" -q "clientId=$1" --fields id --format csv --noquotes; }
ID=$(id_client "$CLIENT")
if [ -z "$ID" ]; then
    kc create clients -r "$REALM" -f - > /dev/null <<EOF
{ "clientId": "$CLIENT", "name": "Backend ERP SODEPA", "enabled": true, "publicClient": false,
  "secret": "$KEYCLOAK_CLIENT_SECRET", "standardFlowEnabled": false, "implicitFlowEnabled": false,
  "directAccessGrantsEnabled": true, "serviceAccountsEnabled": true,
  "protocolMappers": [{ "name": "USER_ID", "protocol": "openid-connect",
    "protocolMapper": "oidc-usermodel-attribute-mapper",
    "config": { "user.attribute": "USER_ID", "claim.name": "USER_ID", "jsonType.label": "String",
      "access.token.claim": "true", "id.token.claim": "false", "userinfo.token.claim": "false" } }] }
EOF
    ID=$(id_client "$CLIENT")
    echo "Client $CLIENT cree."
else
    kc update "clients/$ID" -r "$REALM" --merge -f - > /dev/null <<EOF
{ "secret": "$KEYCLOAK_CLIENT_SECRET" }
EOF
fi

# Le backend cree et gere les comptes, rien de plus.
kc add-roles -r "$REALM" --uusername "service-account-$CLIENT" --cclientid realm-management \
    --rolename manage-users --rolename view-users --rolename query-users > /dev/null

echo "Keycloak pret : realm $REALM, client $CLIENT."
