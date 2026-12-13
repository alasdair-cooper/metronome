#!/bin/sh
set -eu

: "${PLAY_ACCESS_TOKEN:?Set the Google Play OAuth access token}"
bundle="${1:?Supply the signed App Bundle path}"
test -s "$bundle"
version=$(jq -er '.versionCode | select(type == "number" and . > 0 and . == floor)' android/version.json)
api=https://androidpublisher.googleapis.com
app=androidpublisher/v3/applications/alasdaircooper.metronome

play() {
    curl --silent --show-error --fail-with-body --max-time 300 \
        --header "Authorization: Bearer $PLAY_ACCESS_TOKEN" "$@"
}

created=$(play -X POST "$api/$app/edits")
edit=$(printf '%s' "$created" | jq -er '.id | strings | select(length > 0)')
edit_url="$api/$app/edits/$edit"
# Discard unsuccessful or no-op edits. Do not retry mutations automatically.
trap 'play -X DELETE "$edit_url" >/dev/null 2>&1 || true' EXIT

tracks=$(play "$edit_url/tracks")
# Google documents `qa`; Play also exposes `internal` as the track identifier.
track=$(printf '%s' "$tracks" | jq -er '
    [.tracks[].track | select(. == "internal" or . == "qa")] |
    if length == 1 then .[0] else error("Could not identify one internal testing track") end')
latest=$(printf '%s' "$tracks" | jq -er --arg track "$track" '
    [.tracks[] | select(.track == $track) | .releases[]? | .versionCodes[]? | tonumber] |
    max // 0')
if [ "$version" -lt "$latest" ]; then
    echo "Refusing to replace internal version $latest with older version $version." >&2
    exit 1
fi
if [ "$version" -eq "$latest" ]; then
    echo "Version $version is already on the internal testing track; no changes made."
    exit 0
fi

uploaded=$(play -X POST -H 'Content-Type: application/octet-stream' \
    --data-binary "@$bundle" "$api/upload/$app/edits/$edit/bundles?uploadType=media")
printf '%s' "$uploaded" | jq -e --argjson version "$version" '.versionCode == $version' >/dev/null

release=$(jq -cn --arg track "$track" --arg version "$version" \
    '{track: $track, releases: [{versionCodes: [$version], status: "completed"}]}')
play -X PUT -H 'Content-Type: application/json' --data "$release" "$edit_url/tracks/$track"
play -X POST "$edit_url:commit"
trap - EXIT
echo "Committed version $version to Google Play internal testing."
