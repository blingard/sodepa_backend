#!/bin/bash
# attendre.sh : rend la main quand l'API de la campagne répond (deux minutes au plus).
for i in $(seq 60); do curl -s -o /dev/null -m 2 -H 'X-Correlation-Id: attente' http://127.0.0.1:8085/v3/api-docs/swagger-config && { echo "API prête"; exit 0; }; sleep 2; done; echo "API muette"; exit 1
