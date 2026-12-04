#!/bin/bash
# ============================================================================
#  Bouwt de backend en zet hem op de server (systemd-service rds).
#
#  Gebruik:  ./build-deploy-backend.sh            (gewone deploy, data blijft)
#            ./build-deploy-backend.sh --reseed   (database leeg en opnieuw
#                                                  opbouwen met de seeds)
#            REMOTE=root@<host> ./build-deploy-backend.sh
#
#  --reseed gooit het schema public van de database op de server weg, terwijl
#  de backend stilstaat. Bij de start draait Flyway dan alles opnieuw: de basis
#  (db/migration) en de startdata van De Kwinne met haar inkoop (db/seed).
#  ALLE gegevens in die database verdwijnen, ook wat er na de seed bij kwam.
#  Het script vraagt daarom eerst om bevestiging.
#  Database en eigenaar zijn te overschrijven met DB_NAME en DB_OWNER.
# ============================================================================
set -euo pipefail

cd "$(dirname "$0")"
source ./remote.sh
DB_NAME="${DB_NAME:-rdsdb}"
DB_OWNER="${DB_OWNER:-rds}"

RESEED=false
for arg in "$@"; do
    case "$arg" in
        --reseed) RESEED=true ;;
        *) echo "FOUT: onbekende parameter '$arg' (alleen --reseed)." >&2; exit 1 ;;
    esac
done

# Psql als postgres op de server; runuser bestaat op elke Linux, sudo niet altijd.
remote_psql() {
    ssh "$REMOTE" "runuser -u postgres -- psql -v ON_ERROR_STOP=1 -X -q -d $DB_NAME $*"
}

if $RESEED; then
    echo "*************************"
    echo "* Check database $DB_NAME op $REMOTE"
    echo "*************************"
    # Vooraf, terwijl de backend nog draait: bestaan database en eigenaar?
    if [ "$(remote_psql "-tAc \"SELECT 1 FROM pg_roles WHERE rolname = '$DB_OWNER'\"")" != "1" ]; then
        echo "FOUT: database $DB_NAME of gebruiker $DB_OWNER niet gevonden op $REMOTE." >&2
        exit 1
    fi
    echo "LET OP: --reseed wist ALLE gegevens in database $DB_NAME op $REMOTE"
    echo "en bouwt die opnieuw op met de basis en de seeds van De Kwinne."
    read -r -p "Typ '$DB_NAME' om door te gaan: " answer < /dev/tty
    if [ "$answer" != "$DB_NAME" ]; then
        echo "Afgebroken: er is niets gewijzigd."
        exit 1
    fi
fi

echo "*************************"
echo "* Build backend"
echo "*************************"
cd ../..
mvn clean package -DskipTests=true

echo "*************************"
echo "* Stop remote backend"
echo "*************************"
ssh "$REMOTE" "systemctl stop rds"

echo "*************************"
echo "* Copy backend to remote"
echo "*************************"
scp target/rds-0.0.1-SNAPSHOT.jar "$REMOTE":/opt/rds

if $RESEED; then
    echo "*************************"
    echo "* Leeg database $DB_NAME"
    echo "*************************"
    # Eén transactie: lukt het niet, dan blijft de database zoals hij was.
    remote_psql "-1 -c \"SET client_min_messages = warning\" -c \"DROP SCHEMA public CASCADE\" -c \"CREATE SCHEMA public AUTHORIZATION $DB_OWNER\""
fi

echo "*************************"
echo "* Start remote backend"
echo "*************************"
ssh "$REMOTE" "systemctl start rds"
if $RESEED; then
    echo "Flyway bouwt de database bij deze start opnieuw op; volg het met:"
    echo "  ssh $REMOTE journalctl -u rds -f"
fi
echo "READY!!!"
