#!/usr/bin/env bash
#
# 09-sign.sh - zipalign and sign the APK (v2 + v3) with the configured keystore.

log "[9/9] zipalign"
if [ "$UNSIGNED" -eq 1 ]; then
    OUT_APK="${OUT_APK%.apk}-unsigned.apk"
    zipalign -f -p 4 "$BUILD_DIR/unaligned.apk" "$OUT_APK"
    return 0
fi

if [ ! -f "$KEYSTORE" ]; then
    if [ "${LOCAL_RELEASE_KEY:-0}" -eq 1 ]; then
        log "[sign] no release key yet; generating local release keystore at $KEYSTORE"
        mkdir -p "$(dirname "$KEYSTORE")"
        keytool -genkeypair \
            -keystore "$KEYSTORE" \
            -storetype PKCS12 \
            -alias "$KEY_ALIAS" \
            -keyalg RSA \
            -keysize 2048 \
            -validity 10000 \
            -storepass "$STORE_PASS" \
            -keypass "$KEY_PASS" \
            -dname "CN=Antigravity Local Release, O=Antigravity" >/dev/null 2>&1
    else
        die "configured release keystore not found: $KEYSTORE"
    fi
fi

zipalign -f -p 4 "$BUILD_DIR/unaligned.apk" "$BUILD_DIR/aligned.apk"
apksigner sign \
    --v1-signing-enabled false \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --ks "$KEYSTORE" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass env:STORE_PASS \
    --key-pass env:KEY_PASS \
    --out "$OUT_APK" \
    "$BUILD_DIR/aligned.apk"
