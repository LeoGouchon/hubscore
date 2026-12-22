#!/usr/bin/env bash
# Prints an access token from the LOCAL identity server, through its authorization-code flow with PKCE.
# Development only: use it with the identity server's seed accounts (admin@gmail.com / admin, user@gmail.com / user).
#
#   TOKEN=$(./scripts/dev-token.sh admin@gmail.com admin)
#   curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me
#
# Overridable: IDENTITY_URL (http://localhost:8081), CLIENT_ID (kicker-client), REDIRECT_URI (http://localhost:5173/),
# RESOURCE (default-api). The client and its redirect URI must be declared in the identity server's config.yml.
# IDENTITY_URL must be http://localhost[:port] or http://127.0.0.1[:port]: any other server is refused.
set -uo pipefail

if [ $# -ne 2 ]; then
  echo "usage: $0 <email> <password>" >&2
  exit 2
fi

ID=${IDENTITY_URL:-http://localhost:8081}
CLIENT=${CLIENT_ID:-kicker-client}
REDIRECT=${REDIRECT_URI:-http://localhost:5173/}
RESOURCE=${RESOURCE:-default-api}
EMAIL=$1
PASS=$2

# Local identity server only: never a shared or production one (real passwords would end up in the shell history).
# Strict match: host then an optional numeric port, nothing else (rejects http://localhost:8081@other.host).
if [[ ! $ID =~ ^http://(localhost|127\.0\.0\.1)(:[0-9]{1,5})?/?$ ]]; then
  echo "Refused: IDENTITY_URL must be a local identity server (http://localhost[:port] or http://127.0.0.1[:port])." >&2
  exit 2
fi
ID=${ID%/}

urlencode() { local s=$1 out="" c i; for ((i = 0; i < ${#s}; i++)); do c=${s:i:1}; case $c in [a-zA-Z0-9.~_-]) out+=$c ;; *) out+=$(printf '%%%02X' "'$c") ;; esac; done; printf '%s' "$out"; }

W=$(mktemp -d)
trap 'rm -rf "$W"' EXIT
C=(-s -c "$W/jar" -b "$W/jar")

VERIFIER=$(head -c 48 /dev/urandom | base64 | tr -d '=+/\n' | cut -c1-64)
CHALLENGE=$(printf '%s' "$VERIFIER" | openssl dgst -binary -sha256 | base64 | tr '+/' '-_' | tr -d '=\n')
AUTH="$ID/oauth2/authorize?response_type=code&client_id=$CLIENT&redirect_uri=$(urlencode "$REDIRECT")"
AUTH+="&scope=openid%20profile%20email&state=dev&nonce=dev&code_challenge=$CHALLENGE&code_challenge_method=S256"
AUTH+="&resource=$RESOURCE"

# 1. start the flow (redirects to the login form), 2. read the CSRF token, 3. log in
curl "${C[@]}" -o /dev/null "$AUTH"
curl "${C[@]}" -o "$W/login.html" "$ID/login"
CSRF=$(grep -o '_csrf"[^>]*value="[^"]*"' "$W/login.html" | sed 's/.*value="//; s/"$//' | head -1)
curl "${C[@]}" -o /dev/null -D "$W/login.h" -X POST "$ID/login" \
  --data-urlencode "username=$EMAIL" --data-urlencode "password=$PASS" --data-urlencode "_csrf=$CSRF"

# 4. resume the authorization request: it redirects to the client with the code
NEXT=$(grep -i '^Location:' "$W/login.h" | sed 's/^[Ll]ocation: //' | tr -d '\r')
curl "${C[@]}" -o /dev/null -D "$W/authorize.h" "${NEXT:-$AUTH}"
LOC=$(grep -i '^Location:' "$W/authorize.h" | sed 's/^[Ll]ocation: //' | tr -d '\r')
CODE=$(printf '%s' "$LOC" | sed -n 's/.*[?&]code=\([^&]*\).*/\1/p')
if [ -z "$CODE" ]; then
  echo "No authorization code: wrong credentials, identity server down, or client not declared." >&2
  echo "Last redirect: ${LOC:-none}" >&2
  exit 1
fi

# 5. exchange the code for the tokens
curl -s -X POST "$ID/oauth2/token" -o "$W/token.json" \
  --data-urlencode grant_type=authorization_code --data-urlencode "client_id=$CLIENT" \
  --data-urlencode "code=$CODE" --data-urlencode "redirect_uri=$REDIRECT" --data-urlencode "code_verifier=$VERIFIER"
TOKEN=$(sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p' "$W/token.json")
if [ -z "$TOKEN" ]; then
  echo "Token exchange failed: $(head -c 300 "$W/token.json")" >&2
  exit 1
fi
printf '%s\n' "$TOKEN"
