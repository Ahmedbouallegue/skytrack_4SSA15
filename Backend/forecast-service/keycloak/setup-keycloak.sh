#!/usr/bin/env bash
# Configure Keycloak pour le Forecast Service : realm SkyTrack, client forecast-service, rôles user / admin,
# et deux comptes de test (admin / admin -> rôle admin, user / user -> rôle user).
# Idempotent : peut être relancé sans rien casser.
#
# Prérequis : un conteneur Keycloak 26 nommé "keycloak", par exemple :
#   docker run -d --name keycloak -p 8089:8080 \
#     -e KC_BOOTSTRAP_ADMIN_USERNAME=admin -e KC_BOOTSTRAP_ADMIN_PASSWORD=admin \
#     quay.io/keycloak/keycloak:26.0 start-dev
# Usage (Git Bash / Linux / macOS) : bash Backend/forecast-service/keycloak/setup-keycloak.sh
set -euo pipefail
export MSYS_NO_PATHCONV=1                       # Git Bash : ne pas convertir /opt/... en chemin Windows
CONTAINER=${KEYCLOAK_CONTAINER:-keycloak}
REALM=SkyTrack
CLIENT=forecast-service
kc() { docker exec "$CONTAINER" /opt/keycloak/bin/kcadm.sh "$@"; }

kc config credentials --server http://localhost:8080 --realm master \
   --user "${KEYCLOAK_ADMIN:-admin}" --password "${KEYCLOAK_ADMIN_PASSWORD:-admin}" >/dev/null

kc get "realms/$REALM" >/dev/null 2>&1 || kc create realms -s realm=$REALM -s enabled=true -s displayName=SkyTrack

if ! kc get clients -r $REALM -q clientId=$CLIENT --fields id | grep -q '"id"'; then
  kc create clients -r $REALM -s clientId=$CLIENT -s name=$CLIENT -s enabled=true -s protocol=openid-connect \
    -s publicClient=false -s clientAuthenticatorType=client-secret \
    -s standardFlowEnabled=true -s directAccessGrantsEnabled=true -s serviceAccountsEnabled=true \
    -s rootUrl=http://localhost:8082 -s 'redirectUris=["http://localhost:8082/*"]' -s 'webOrigins=["http://localhost:8082"]'
fi
CID=$(kc get clients -r $REALM -q clientId=$CLIENT --fields id | grep -oE '[0-9a-f-]{36}')

for role in user admin; do
  kc get "clients/$CID/roles/$role" -r $REALM >/dev/null 2>&1 || kc create "clients/$CID/roles" -r $REALM -s name=$role
done

create_user() {   # create_user <username> <rôle> ; mot de passe = nom d'utilisateur (comptes de test locaux)
  local user=$1 role=$2
  kc get users -r $REALM -q username=$user -q exact=true --fields id | grep -q '"id"' ||
    kc create users -r $REALM -s username=$user -s enabled=true -s emailVerified=true \
      -s email=$user@skytrack.local -s firstName=SkyTrack -s lastName=$user
  kc set-password -r $REALM --username $user --new-password $user
  kc add-roles -r $REALM --uusername $user --cclientid $CLIENT --rolename $role
}
create_user admin admin
create_user user user

echo "Realm $REALM prêt. Secret du client $CLIENT :"
kc get "clients/$CID/client-secret" -r $REALM | grep '"value"'
