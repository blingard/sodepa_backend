#!/bin/bash
# relancer.sh : arrête l'API de la campagne (port 8085), puis la relance avec les classes du moment. À lancer en arrière-plan.
ICI=$(cd "$(dirname "$0")" && pwd)
PID=$(netstat -ano | grep -E ':8085 .*LISTENING' | awk '{print $NF}' | head -1)
[ -n "$PID" ] && { taskkill //F //PID "$PID" 2>/dev/null || kill "$PID"; sleep 2; }
mkdir -p "$ICI/../../target/campagne"; : > "$ICI/../../target/campagne/api.log"; cp -r "$ICI/../../src/main/resources/." "$ICI/../../target/classes/"
exec bash "$ICI/serveur.sh" > "$ICI/../../target/campagne/api.log" 2>&1
