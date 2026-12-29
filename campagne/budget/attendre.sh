#!/bin/bash
# attendre.sh : rend la main quand l'API de la campagne a fini de démarrer (cinq minutes au plus). Un port ouvert ne suffit pas : le
# peuplement tourne encore, et remettre une photo de la base couperait ses connexions.
J="$(cd "$(dirname "$0")" && pwd)/../../target/campagne/api.log"
for i in $(seq 150); do grep -q "Started ErpApplication" "$J" 2>/dev/null && grep -q "ApplicationReady" "$J" && curl -s -o /dev/null -m 2 -H 'X-Correlation-Id: attente' http://127.0.0.1:8085/v3/api-docs/swagger-config && { echo "API prête"; exit 0; }; sleep 2; done; echo "API muette"; exit 1
