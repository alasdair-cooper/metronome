#!/bin/sh
set -eu

: "${ANDROID_KEYSTORE:?Set the keystore path}"
: "${ANDROID_KEY_ALIAS:?Set the signing key alias}"
: "${ANDROID_KEYSTORE_PASSWORD:?Set the keystore password}"
: "${ANDROID_KEY_PASSWORD:?Set the signing key password}"

unsigned=android/app/build/outputs/bundle/release/app-release.aab
output="${1:?Supply the signed App Bundle output path}"

jarsigner -keystore "$ANDROID_KEYSTORE" -storepass:env ANDROID_KEYSTORE_PASSWORD \
    -keypass:env ANDROID_KEY_PASSWORD -signedjar "$output" "$unsigned" "$ANDROID_KEY_ALIAS"
jarsigner -verify -strict -keystore "$ANDROID_KEYSTORE" \
    -storepass:env ANDROID_KEYSTORE_PASSWORD "$output" "$ANDROID_KEY_ALIAS"
