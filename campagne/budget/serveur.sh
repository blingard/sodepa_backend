#!/bin/bash
# serveur.sh : lance l'API sur 8085 avec la pile de la campagne et l'horloge pilotable. SEMER=true au premier lancement, DEBIT=true pour garder la limitation.
# Série L : ROYAUME=… change de royaume Keycloak, CODE=<dossier> lance les classes d'une autre copie du dépôt.
ICI=$(cd "$(dirname "$0")" && pwd); cd "$ICI/../.." || exit 1
set -a; . ./.env
JAVA_HOME="${JAVA_21:-/c/Program Files/Java/jdk-21.0.11}"; PATH="$JAVA_HOME/bin:$PATH"
PROFILE=test; SERVER_PORT=8085; BACK_END_BASE_URL=http://localhost:8085; VAULT_URI=http://localhost:1
DB_URL=jdbc:postgresql://localhost:5450/sodepa; DB_DDL=update; DB_SHOW_SQL=false; DB_SHOW_SQL_FORMAT=false
REDIS_IP=localhost; REDIS_PORT=6390; RABBITMQ_IP=localhost; RABBITMQ_PORT=5682
[ -n "$CLICKHOUSE_PASSWORD" ] || CLICKHOUSE_PASSWORD=$(printf '%s' "${DB_PASSWORD}campagne-budget" | sha256sum | cut -c1-20)
CLICKHOUSE_HOST=localhost; CLICKHOUSE_PORT=8199; CLICKHOUSE_DB=default
KEYCLOAK_SERVER_URL=http://localhost:8071; KEYCLOAK_REALM=${ROYAUME:-sodepa}; KEYCLOAK_CLIENT_ID=sodepa
JWT_URI=http://localhost:8071/realms/$KEYCLOAK_REALM; JWK_URI=$JWT_URI/protocol/openid-connect/certs
MINIO_ENDPOINT=http://localhost:7014; MINIO_FILEURL=http://localhost:7014; COLLABORA_URL=http://localhost:9980
SODEPA_SEED_ENABLED=${SEMER:-false}; SODEPA_PURGE_ON_STARTUP=false; SODEPA_SEED_KEEP_BOOTSTRAP_ROOTS=true
APP_INTERCEPTOR_THROTTLE_ENABLED=${DEBIT:-false}; SPRINGDOC_ENABLED=true; CORS_ALLOWED_ORIGINS=http://localhost:4310
set +a
c(){ cygpath -m "$1" 2>/dev/null || echo "$1"; }; P=$(uname | grep -qi mingw && echo ';' || echo ':')
mkdir -p target/campagne/classes target/campagne/etat
[ target/campagne/cp.txt -nt pom.xml ] || ./mvnw -B -q -o dependency:build-classpath -Dmdep.outputFile="$(c "$PWD")/target/campagne/cp.txt" || exit 1
CP="$(c "$PWD")/target/campagne/classes$P$(c "${CODE:-$PWD}")/target/classes$P$(cat target/campagne/cp.txt)"
printf '%s\n' -cp "\"$(printf '%s' "$CP" | sed 's#\\#/#g')\"" > target/campagne/args
javac -nowarn --release 21 -d target/campagne/classes @target/campagne/args "$(c "$ICI")/horloge/com/sodepa/campagne/HorlogeCampagne.java" || exit 1
cd target && exec java -Xmx1100m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Dfile.encoding=UTF-8 "-Dcampagne.etat=$(c "$PWD")/campagne/etat" -Dspring.devtools.restart.enabled=false -Dspring.main.sources=com.sodepa.campagne.HorlogeCampagne @campagne/args com.sodepa.erp.ErpApplication
