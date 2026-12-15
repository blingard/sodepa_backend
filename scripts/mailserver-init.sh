#!/bin/bash
# Service mailserver-init de docker-compose : prépare la configuration de
# docker-mailserver (dossier partagé avec le backend, qui y écrit les boîtes).
#
# - docker-mailserver refuse de démarrer sans aucun compte : on crée un compte
#   technique postmaster@<domaine>, avec un mot de passe aléatoire jamais
#   affiché ni gardé (la boîte reçoit les rapports de non-remise).
# - Essais locaux : rien ne part vers Internet ; un envoi vers l'extérieur est
#   rejeté avec un message explicite.
set -eu
DOSSIER=/tmp/docker-mailserver
DOMAINE=${MESSAGERIE_DOMAINE:-sodepa.cm}
mkdir -p "$DOSSIER"

COMPTES="$DOSSIER/postfix-accounts.cf"
if ! grep -qs '|' "$COMPTES"; then
    MOT_DE_PASSE=$(head -c 32 /dev/urandom | base64 | tr -d '=+/\n')
    EMPREINTE=$(doveadm pw -s SHA512-CRYPT -p "$MOT_DE_PASSE")
    unset MOT_DE_PASSE
    printf 'postmaster@%s|%s\n' "$DOMAINE" "$EMPREINTE" >> "$COMPTES"
    echo "Compte technique postmaster@$DOMAINE créé."
fi

PRINCIPAL="$DOSSIER/postfix-main.cf"
if ! grep -qs '^default_transport' "$PRINCIPAL"; then
    echo 'default_transport = error:Envoi hors de la messagerie interne desactive (essais)' >> "$PRINCIPAL"
    echo "Envoi vers l'extérieur désactivé."
fi
echo "Configuration de docker-mailserver prête."
