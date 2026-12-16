#!/bin/sh
# Télécharge dans /modeles le modèle de reconnaissance et le détecteur de parole.
# Serveur sans Internet : déposer les deux fichiers dans le volume à la main.
set -eu

# Empreintes des modèles connus. Un autre modèle est pris tel quel, avec un avertissement.
empreinte() {
  case "$1" in
    ggml-large-v3-turbo-q5_0.bin) echo "394221709cd5ad1f40c46e6031ca61bce88931e6e088c188294c6d5a55ffa7e2" ;;
    ggml-small-q5_1.bin) echo "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb" ;;
    ggml-silero-v5.1.2.bin) echo "29940d98d42b91fbd05ce489f3ecf7c72f0a42f027e4875919a28fb4c04ea2cf" ;;
    *) echo "" ;;
  esac
}

prendre() {
  fichier=$1
  adresse=$2
  if [ -s "/modeles/$fichier" ]; then
    echo "$fichier : déjà là."
    return
  fi
  echo "$fichier : téléchargement..."
  curl -fSL --retry 5 -o "/modeles/$fichier.partiel" "$adresse/$fichier"
  attendue=$(empreinte "$fichier")
  if [ -z "$attendue" ]; then
    echo "$fichier : modèle inconnu, non vérifié."
  else
    # Un fichier abîmé n'est pas mis en place ; le prochain essai le remplace.
    echo "$attendue  /modeles/$fichier.partiel" | sha256sum -c -
  fi
  mv "/modeles/$fichier.partiel" "/modeles/$fichier"
}

prendre "$MODELE" https://huggingface.co/ggerganov/whisper.cpp/resolve/main
prendre ggml-silero-v5.1.2.bin https://huggingface.co/ggml-org/whisper-vad/resolve/main
