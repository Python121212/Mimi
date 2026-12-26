#!/usr/bin/env bash
set -euo pipefail
umask 077

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
properties_file="${MIMI_RELEASE_PROPERTIES:-$root_dir/.mimi-release/signing.properties}"
tmp_dir=""

cleanup() {
  if [[ -n "${tmp_dir:-}" && -d "$tmp_dir" ]]; then
    rm -rf -- "$tmp_dir"
  fi
}
trap cleanup EXIT

if ! command -v java >/dev/null 2>&1 || ! command -v javac >/dev/null 2>&1; then
  echo "JDK 17 or later is required. Set JAVA_HOME and add it to PATH." >&2
  exit 1
fi

read_property() {
  local key="$1"
  if [[ -f "$properties_file" ]]; then
    sed -n "s/^${key}=//p" "$properties_file" | tail -n 1
  fi
}

# Read the ignored local properties file without printing or sourcing it.
if [[ -f "$properties_file" ]]; then
  if [[ -z "${MIMI_RELEASE_STORE_FILE:-}" ]]; then
    MIMI_RELEASE_STORE_FILE="$(read_property MIMI_RELEASE_STORE_FILE)"
  fi
  if [[ -z "${MIMI_RELEASE_STORE_FILE_BASE64:-}" ]]; then
    MIMI_RELEASE_STORE_FILE_BASE64="$(read_property MIMI_RELEASE_STORE_FILE_BASE64)"
  fi
  if [[ -z "${MIMI_RELEASE_STORE_PASSWORD:-}" ]]; then
    MIMI_RELEASE_STORE_PASSWORD="$(read_property MIMI_RELEASE_STORE_PASSWORD)"
  fi
  if [[ -z "${MIMI_RELEASE_KEY_ALIAS:-}" ]]; then
    MIMI_RELEASE_KEY_ALIAS="$(read_property MIMI_RELEASE_KEY_ALIAS)"
  fi
  if [[ -z "${MIMI_RELEASE_KEY_PASSWORD:-}" ]]; then
    MIMI_RELEASE_KEY_PASSWORD="$(read_property MIMI_RELEASE_KEY_PASSWORD)"
  fi
fi

if [[ -z "${MIMI_RELEASE_STORE_FILE:-}" ]]; then
  if [[ -f "$root_dir/.mimi-release/mimi-release.p12" ]]; then
    MIMI_RELEASE_STORE_FILE="$root_dir/.mimi-release/mimi-release.p12"
  elif [[ -n "${MIMI_RELEASE_STORE_FILE_BASE64:-}" ]]; then
    tmp_dir="$(mktemp -d "${TMPDIR:-/tmp}/mimi-release.XXXXXX")"
    if ! printf '%s' "$MIMI_RELEASE_STORE_FILE_BASE64" | base64 --decode > "$tmp_dir/mimi-release.p12"; then
      printf '%s' "$MIMI_RELEASE_STORE_FILE_BASE64" | base64 -D > "$tmp_dir/mimi-release.p12"
    fi
    chmod 600 "$tmp_dir/mimi-release.p12"
    MIMI_RELEASE_STORE_FILE="$tmp_dir/mimi-release.p12"
  else
    echo "No release keystore found. Create .mimi-release/signing.properties or set MIMI_RELEASE_STORE_FILE." >&2
    exit 1
  fi
fi

if [[ "$MIMI_RELEASE_STORE_FILE" != /* ]]; then
  MIMI_RELEASE_STORE_FILE="$root_dir/$MIMI_RELEASE_STORE_FILE"
fi

for variable in MIMI_RELEASE_STORE_FILE MIMI_RELEASE_STORE_PASSWORD MIMI_RELEASE_KEY_ALIAS MIMI_RELEASE_KEY_PASSWORD; do
  if [[ -z "${!variable:-}" ]]; then
    echo "Missing $variable. Check .mimi-release/signing.properties or the environment." >&2
    exit 1
  fi
done

if [[ ! -f "$MIMI_RELEASE_STORE_FILE" ]]; then
  echo "Release keystore does not exist: $MIMI_RELEASE_STORE_FILE" >&2
  exit 1
fi

export MIMI_RELEASE_STORE_FILE MIMI_RELEASE_STORE_PASSWORD
export MIMI_RELEASE_KEY_ALIAS MIMI_RELEASE_KEY_PASSWORD

cd "$root_dir"
./gradlew :app:assembleRelease --no-daemon "$@"

apk="$root_dir/app/build/outputs/apk/release/app-release.apk"
if [[ ! -f "$apk" ]]; then
  apk="$(find "$root_dir/app/build/outputs/apk/release" -maxdepth 1 -type f -name '*.apk' -print -quit 2>/dev/null || true)"
fi
if [[ -z "$apk" || ! -f "$apk" ]]; then
  echo "Release APK was not found under app/build/outputs/apk/release/." >&2
  exit 1
fi

apksigner_bin="$(command -v apksigner || true)"
if [[ -z "$apksigner_bin" ]]; then
  for sdk_root in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}"; do
    if [[ -n "$sdk_root" && -d "$sdk_root/build-tools" ]]; then
      apksigner_bin="$(find "$sdk_root/build-tools" -type f -name apksigner -print -quit 2>/dev/null || true)"
      if [[ -n "$apksigner_bin" ]]; then
        break
      fi
    fi
  done
fi

if [[ -n "$apksigner_bin" ]]; then
  "$apksigner_bin" verify --verbose --print-certs "$apk"
elif command -v jarsigner >/dev/null 2>&1; then
  if jarsigner -verify "$apk"; then
    echo "Note: jarsigner checked the JAR signature. Use apksigner for full APK v2/v3 verification." >&2
  else
    echo "jarsigner could not verify the APK; install apksigner for full signature verification." >&2
  fi
else
  echo "APK built, but apksigner is unavailable; signature verification was not run." >&2
fi

printf 'Signed APK: %s\n' "$apk"
if command -v sha256sum >/dev/null 2>&1; then
  sha256sum "$apk"
fi
