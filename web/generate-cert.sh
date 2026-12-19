#!/bin/sh
set -eu

cert=/etc/nginx/certs/server.crt
key=/etc/nginx/certs/server.key

if [ -s "$cert" ] && [ -s "$key" ]; then
    exit 0
fi

if [ -e "$cert" ] || [ -e "$key" ]; then
    echo "HTTPS: ve web/certs musí být server.crt i server.key" >&2
    exit 1
fi

openssl req -x509 -newkey rsa:2048 -nodes -days 3650 \
    -subj "/CN=localhost" \
    -addext "subjectAltName=DNS:localhost,IP:127.0.0.1" \
    -addext "extendedKeyUsage=serverAuth" \
    -keyout "$key" -out "$cert" 2>/dev/null
echo "HTTPS: vytvořen self-signed certifikát pro localhost"
