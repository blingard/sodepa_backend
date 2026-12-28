#!/bin/bash
# pile.sh demarrer|arreter : services de la campagne, dans des conteneurs campagne-* qui n'appartiennent qu'à elle.
# Les secrets viennent du .env du dépôt ; le compte d'administration de Keycloak ne vit que le temps du conteneur.
cd "$(dirname "$0")/../.." || exit 1
export MSYS_NO_PATHCONV=1; set -a; . ./.env; set +a
R=campagne-budget; ADM=$(printf '%s' "$DB_PASSWORD$R" | sha256sum | cut -c1-20)
# Le .env du dépôt laisse ClickHouse sans mot de passe : l'image 26 refuse alors toute connexion venue de l'hôte.
[ -n "$CLICKHOUSE_PASSWORD" ] || CLICKHOUSE_PASSWORD=$ADM
KC=quay.io/keycloak/keycloak:26.0.0; S3=pgsty/silo:RELEASE.2026-11-12T00-00-00Z
if [ "$1" = arreter ]; then
  docker ps -aq --filter "name=^campagne-" | xargs -r docker rm -f -v >/dev/null; docker network rm $R >/dev/null 2>&1; echo "pile arrêtée"; exit
fi
docker network create $R >/dev/null 2>&1
r(){ docker run -d --network $R "$@" >/dev/null; }
r --name campagne-pg -p 127.0.0.1:5450:5432 -e POSTGRES_DB=sodepa -e POSTGRES_USER="$DB_USERNAME" -e POSTGRES_PASSWORD="$DB_PASSWORD" postgres:15 &
r --name campagne-redis -p 127.0.0.1:6390:6379 redis:7-alpine redis-server --requirepass "$REDIS_PASSWORD" &
r --name campagne-rabbit -p 127.0.0.1:5682:5672 -e RABBITMQ_DEFAULT_USER="$RABBITMQ_USERNAME" -e RABBITMQ_DEFAULT_PASS="$RABBITMQ_PASSWORD" rabbitmq:3.13.1-management &
r --name campagne-kc -p 127.0.0.1:8071:8080 -e KEYCLOAK_ADMIN=admin -e KEYCLOAK_ADMIN_PASSWORD="$ADM" $KC start-dev &
r --name campagne-minio -p 127.0.0.1:7014:9000 -e MINIO_ROOT_USER="$MINIO_ACCESS_KEY" -e MINIO_ROOT_PASSWORD="$MINIO_SECRET_KEY" $S3 server /data &
r --name campagne-clickhouse -p 127.0.0.1:8199:8123 --ulimit nofile=262144:262144 --memory 900m -e CLICKHOUSE_USER="$CLICKHOUSE_USERNAME" -e CLICKHOUSE_PASSWORD="$CLICKHOUSE_PASSWORD" clickhouse/clickhouse-server:26.7 &
wait
for i in $(seq 1 45); do curl -sf -o /dev/null http://localhost:8071/realms/master && break; sleep 2; done
docker run --rm --network $R -e KEYCLOAK_URL=http://campagne-kc:8080 -e KEYCLOAK_ADMIN=admin -e KEYCLOAK_ADMIN_PASSWORD="$ADM" -e KEYCLOAK_REALM=sodepa -e KEYCLOAK_CLIENT_ID=sodepa -e KEYCLOAK_CLIENT_SECRET="$KEYCLOAK_CLIENT_SECRET" -v "$(cygpath -m "$PWD" 2>/dev/null || pwd)/scripts/keycloak-init.sh:/keycloak-init.sh:ro" --entrypoint /bin/bash $KC /keycloak-init.sh 2>&1 | tail -2
docker run --rm --network $R -e A="$MINIO_ACCESS_KEY" -e B="$MINIO_SECRET_KEY" --entrypoint /bin/sh $S3 -c 'mcli alias set m http://campagne-minio:9000 $A $B >/dev/null; mcli mb --ignore-existing m/avatars m/sodepa-ged-travail m/sodepa-visio; mcli version enable m/sodepa-ged-travail; mcli mb --ignore-existing --with-lock m/sodepa-ged-archives' 2>&1 | tail -4
docker ps --filter name=campagne- --format '{{.Names}} {{.Status}}'
