#!/bin/sh
# Creates the private bucket of the attachments and its CORS rule. The API never creates buckets.
set -eu
s3() { aws --endpoint-url http://rustfs:9000 s3api "$@"; }

# The server answers before it takes writes, so the first calls may fail.
tries=0
until s3 head-bucket --bucket forum-attachments >/dev/null 2>&1 || s3 create-bucket --bucket forum-attachments; do
  tries=$((tries + 1))
  [ "$tries" -lt 30 ] || exit 1
  sleep 1
done
s3 put-bucket-cors --bucket forum-attachments --cors-configuration file:///init/cors.json
