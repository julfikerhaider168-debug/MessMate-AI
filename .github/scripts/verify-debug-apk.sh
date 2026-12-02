#!/usr/bin/env bash
# Verifies the MessMate AI Debug APK produced by `./gradlew assembleDebug`.
#
# Checks:
#   1. APK exists
#   2. Package name is com.messmate.ai and the APK is debuggable
#   3. APK signature is valid and signed by app/messmate-debug.keystore
#      (SHA-1 / SHA-256 must match the expected fingerprints)
#   4. Firebase configuration (generated from app/google-services.json) is packaged
#
# Usage: .github/scripts/verify-debug-apk.sh [path/to/app-debug.apk]
# Requires ANDROID_HOME (or ANDROID_SDK_ROOT) with build-tools installed, plus jq.
set -uo pipefail

APK="${1:-app/build/outputs/apk/debug/app-debug.apk}"
GOOGLE_SERVICES="${GOOGLE_SERVICES_JSON:-app/google-services.json}"
REPORT="${REPORT_FILE:-apk-verification-report.txt}"
EXPECTED_PACKAGE="com.messmate.ai"
EXPECTED_SHA1="4C:81:7D:75:7C:01:57:72:6E:6D:EB:70:F3:B9:87:26:C6:39:07:DF"
EXPECTED_SHA256="A4:99:86:96:E4:48:27:8F:AD:4A:DF:6F:5A:68:2A:57:BF:E3:1D:E4:75:CB:97:D0:D6:51:98:50:7E:A9:A9:A7"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK" || ! -d "$SDK/build-tools" ]]; then
  echo "::error::ANDROID_HOME/ANDROID_SDK_ROOT with build-tools is required"
  exit 1
fi
BUILD_TOOLS="$(ls -d "$SDK"/build-tools/* | sort -V | tail -n 1)"
AAPT2="$BUILD_TOOLS/aapt2"
APKSIGNER="$BUILD_TOOLS/apksigner"

failures=0
: > "$REPORT"
log()  { echo "$*" | tee -a "$REPORT"; }
pass() { log "PASS: $*"; }
fail() { log "FAIL: $*"; echo "::error::$*"; failures=$((failures + 1)); }
colonize() { tr -d ': \n' | tr '[:lower:]' '[:upper:]' | sed 's/../&:/g; s/:$//'; }

log "MessMate AI Debug APK verification"
log "APK: $APK"
log "Build tools: $BUILD_TOOLS"
log ""

# 1. APK exists -------------------------------------------------------------
if [[ ! -f "$APK" ]]; then
  fail "APK not found at $APK"
  exit 1
fi
pass "APK exists ($(du -h "$APK" | cut -f1), sha256 $(sha256sum "$APK" | cut -d' ' -f1))"

# 2. Package name / debuggable ----------------------------------------------
BADGING="$("$AAPT2" dump badging "$APK" 2>/dev/null)"
PACKAGE="$(echo "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -n 1)"
log "Badging: $(echo "$BADGING" | head -n 1)"
log "Label:   $(echo "$BADGING" | grep -m1 '^application-label:' || true)"
log "Launch:  $(echo "$BADGING" | grep -m1 '^launchable-activity:' || true)"
if [[ "$PACKAGE" == "$EXPECTED_PACKAGE" ]]; then
  pass "Package name is $PACKAGE"
else
  fail "Package name is '$PACKAGE', expected '$EXPECTED_PACKAGE'"
fi
if echo "$BADGING" | grep -q '^application-debuggable'; then
  pass "APK is a debuggable (Debug) build"
else
  fail "APK is not marked debuggable"
fi

# 3. Signature ----------------------------------------------------------------
SIGNER_OUT="$("$APKSIGNER" verify --verbose --print-certs "$APK" 2>&1)"
SIGN_RC=$?
log ""
log "apksigner output:"
echo "$SIGNER_OUT" | grep -E 'Verified using|Number of signers|Signer #1 certificate' | tee -a "$REPORT"
if [[ $SIGN_RC -eq 0 ]]; then
  pass "apksigner verify succeeded"
else
  fail "apksigner verify failed (exit $SIGN_RC)"
fi
ACTUAL_SHA1="$(echo "$SIGNER_OUT" | sed -n 's/^Signer #1 certificate SHA-1 digest: //p' | head -n 1 | colonize)"
ACTUAL_SHA256="$(echo "$SIGNER_OUT" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | head -n 1 | colonize)"
log "Actual   SHA-1:   $ACTUAL_SHA1"
log "Expected SHA-1:   $EXPECTED_SHA1"
log "Actual   SHA-256: $ACTUAL_SHA256"
log "Expected SHA-256: $EXPECTED_SHA256"
[[ "$ACTUAL_SHA1" == "$EXPECTED_SHA1" ]] && pass "SHA-1 matches messmate-debug.keystore" \
  || fail "SHA-1 MISMATCH: APK is NOT signed with app/messmate-debug.keystore"
[[ "$ACTUAL_SHA256" == "$EXPECTED_SHA256" ]] && pass "SHA-256 matches messmate-debug.keystore" \
  || fail "SHA-256 MISMATCH: APK is NOT signed with app/messmate-debug.keystore"

# 4. Firebase configuration ---------------------------------------------------
log ""
RESOURCES="$("$AAPT2" dump resources "$APK" 2>/dev/null)"
res_value() {
  # Prints the string value of string/<name> from `aapt2 dump resources` output.
  echo "$RESOURCES" | grep -A1 -E "string/$1( |$)" | tail -n 1 | sed -n 's/.*"\(.*\)".*/\1/p'
}
EXP_APP_ID="$(jq -r --arg p "$EXPECTED_PACKAGE" '.client[] | select(.client_info.android_client_info.package_name==$p) | .client_info.mobilesdk_app_id' "$GOOGLE_SERVICES")"
EXP_WEB_CLIENT="$(jq -r --arg p "$EXPECTED_PACKAGE" '[.client[] | select(.client_info.android_client_info.package_name==$p) | .oauth_client[] | select(.client_type==3) | .client_id][0]' "$GOOGLE_SERVICES")"
EXP_PROJECT="$(jq -r '.project_info.project_id' "$GOOGLE_SERVICES")"
for name in google_app_id default_web_client_id project_id google_api_key gcm_defaultSenderId; do
  value="$(res_value "$name")"
  if [[ -z "$value" ]]; then
    fail "Firebase resource string/$name is missing from the APK"
    continue
  fi
  case "$name" in
    google_app_id)         expected="$EXP_APP_ID" ;;
    default_web_client_id) expected="$EXP_WEB_CLIENT" ;;
    project_id)            expected="$EXP_PROJECT" ;;
    *)                     expected="" ;;
  esac
  if [[ -n "$expected" && "$value" != "$expected" ]]; then
    fail "string/$name = '$value' does not match google-services.json ('$expected')"
  else
    shown="$value"; [[ "$name" == "google_api_key" ]] && shown="${value:0:8}…"
    pass "Firebase resource string/$name = $shown"
  fi
done

log ""
if [[ $failures -eq 0 ]]; then
  log "RESULT: ALL CHECKS PASSED"
else
  log "RESULT: $failures CHECK(S) FAILED"
fi

if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
  {
    echo "## Debug APK verification"
    echo '```'
    cat "$REPORT"
    echo '```'
  } >> "$GITHUB_STEP_SUMMARY"
fi

exit $(( failures > 0 ? 1 : 0 ))
