#!/bin/bash
# ============================================================================
#  Zet alles op de server: NGINX-config, backend en beide frontends.
#
#  Gebruik:  ./build-deploy-all.sh            (gewone deploy, data blijft)
#            ./build-deploy-all.sh --reseed   (database leeg en opnieuw opbouwen
#                                              met de seeds; zie
#                                              build-deploy-backend.sh)
# ============================================================================
set -euo pipefail

BACKEND_ARGS=()
for arg in "$@"; do
    case "$arg" in
        --reseed) BACKEND_ARGS+=("$arg") ;;
        *) echo "FOUT: onbekende parameter '$arg' (alleen --reseed)." >&2; exit 1 ;;
    esac
done

echo "*************************"
echo "* Build all"
echo "*************************"
cd "$(dirname "$0")"
./deploy-nginx.sh
./build-deploy-backend.sh ${BACKEND_ARGS[@]+"${BACKEND_ARGS[@]}"}
./build-deploy-frontend-employee.sh
./build-deploy-frontend-booker.sh
