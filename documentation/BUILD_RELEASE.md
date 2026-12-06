# FASTORDER PRO — Release Build & Signing Guide

## 1. Versioning
- `applicationId`: `com.fastorderpro.app`
- Initial Release: `versionCode = 1`, `versionName = "1.0.0"`
- `minSdk = 26`, `targetSdk = 35`, `compileSdk = 36.1`
- **Future Releases**: Always increment `versionCode` monotonically (`2`, `3`, ...) and update `versionName` (e.g., `"1.0.1"`, `"1.1.0"`) in `android-app/app/build.gradle.kts` before building.

## 2. Release Signing Setup (Required Before Signed Distribution)
Never commit keystores or passwords to Git.

### Step A — Generate Your Private Upload/Release Keystore (Once)
```powershell
& "C:\Program Files\Java\jdk-21.0.12\bin\keytool.exe" -genkeypair -v `
  -keystore "C:\secure\fastorderpro-release.jks" `
  -alias fastorderpro_release `
  -keyalg RSA -keysize 2048 -validity 10000
```

> [!CAUTION]
> Back up `fastorderpro-release.jks`, its alias, and its passwords in a secure offline password manager/vault. If you lose the keystore, you cannot update existing installations without uninstalling or re-signing under a new identity.

### Step B — Supply Credentials via Environment Variables (PowerShell)
```powershell
$env:FASTORDER_KEYSTORE_PATH = "C:\secure\fastorderpro-release.jks"
$env:FASTORDER_KEY_ALIAS = "fastorderpro_release"
$env:FASTORDER_KEYSTORE_PASSWORD = Read-Host "Keystore password" -AsSecureString | ForEach-Object { [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($_)) }
$env:FASTORDER_KEY_PASSWORD = Read-Host "Key password" -AsSecureString | ForEach-Object { [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($_)) }
```
Alternatively, place an ignored `android-app/keystore.properties` file with either `storeFile`, `storePassword`, `keyAlias`, `keyPassword` OR `FASTORDER_KEYSTORE_PATH`, `FASTORDER_KEYSTORE_PASSWORD`, `FASTORDER_KEY_ALIAS`, `FASTORDER_KEY_PASSWORD`.

## 3. Payment & Support Backend URL Configuration (Required Before Release)
`BuildConfig.PAYMENT_BACKEND_URL` no longer falls back to a placeholder URL. If no valid HTTPS backend URL is configured, the Membership screen displays `"Payment service is not configured yet. Please try again later."` and disables payment activation buttons.

Configure the deployed HTTPS backend base URL (without a trailing `/`) using any of:
- Environment variable: `FASTORDER_PAYMENT_BACKEND_URL` (or `PAYMENT_BACKEND_URL`)
- Gradle property: `-PpaymentBackendUrl=https://<your-backend-domain>`
- Local ignored properties (`android-app/local.properties` or `android-app/keystore.properties`): `paymentBackendUrl=https://<your-backend-domain>`

> [!IMPORTANT]
> Never put `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, or Firebase Admin service-account credentials in the Android APK or `keystore.properties`. Those belong strictly on the Node.js backend host.

## 4. Release Build Commands (from `C:\FASTORDER-PRO\android-app`)
```powershell
.\gradlew.bat clean assembleRelease testReleaseUnitTest lintRelease --no-daemon
```
Output APK: `android-app/app/build/outputs/apk/release/app-release.apk` (or `app-release-unsigned.apk` when signing credentials are not set).

## 4. APK Verification Commands
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.1.0\apksigner.bat" verify --verbose --print-certs "C:\FASTORDER-PRO\android-app\app\build\outputs\apk\release\app-release.apk"
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.1.0\aapt2.exe" dump badging "C:\FASTORDER-PRO\android-app\app\build\outputs\apk\release\app-release.apk"
```

## 5. Installation Command
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r "C:\FASTORDER-PRO\android-app\app\build\outputs\apk\release\app-release.apk"
```

## 6. R8 Mapping File Backup
Preserve `android-app/app/build/outputs/mapping/release/mapping.txt` alongside each tagged release (`v1.0.0-mapping.txt`) to deobfuscate Crashlytics/stack traces.
