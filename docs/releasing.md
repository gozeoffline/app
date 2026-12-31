# Releasing

How a release of Goze is made, and how anyone can check one. The rules behind it are in
[PUBLISHING_RULES.md](../PUBLISHING_RULES.md): nothing is published until every check has passed, and published packages
match the source code they are said to come from.

A release is a tag `vX.Y` on `main` and one APK: the APK that the release gate on GitHub Actions builds from that tag,
signed by a maintainer. Nobody publishes an APK built on their own computer: another system gives other bytes (see
[Building](../README.md#building)). GitHub attests the provenance of the gate's files, and F-Droid's build of the same
tag gives the same bytes.

## Steps

1. **Prepare the version** in one pull request: `versionCode` and `versionName` in `goze/build.gradle`, a dated section
   in `CHANGELOG.md`, `fastlane/metadata/android/*/changelogs/CODE.txt`, the version's table in
   [device-checks.md](device-checks.md), and the build entry of `fdroid/core.goze.yml`.
2. **Run the full gate on the merged commit**, in a clean checkout: `python scripts/verify-release.py`. The pre-push
   hook refuses a `v*` tag unless this run passed on that commit.
3. **Tag the commit**: `git tag -a vX.Y -m "Goze X.Y" COMMIT`, then `git push origin vX.Y`. GitHub Actions runs the gate
   on the tag and attests the provenance of `goze-X.Y-unsigned.apk` and `goze-X.Y.cdx.json` (the SBOM). The recipe's
   `commit` names the tag until it exists; then it becomes the tag's full commit hash, as fdroiddata asks.
4. **Download and check the gate's files**, the artifact `release` of that run (kept for 30 days):

   ```sh
   gh run download RUN_ID --repo gozeoffline/app -n release -D release-X.Y
   cd release-X.Y
   sha256sum -c SHA256SUMS
   gh attestation verify goze-X.Y-unsigned.apk --repo gozeoffline/app \
     --signer-workflow gozeoffline/app/.github/workflows/verify.yml --source-ref refs/tags/vX.Y
   zipalign -c -p 4 goze-X.Y-unsigned.apk
   ```

5. **Sign it** on the maintainer's own computer, with `apksigner` from Android SDK build-tools 34:

   ```sh
   apksigner sign --ks KEYSTORE --ks-key-alias ALIAS --v1-signing-enabled false --v4-signing-enabled false \
     --out goze-X.Y.apk goze-X.Y-unsigned.apk
   ```

   apksigner asks for the password itself. Signing must not change any file of the APK. Goze needs Android 7.0 or
   later, which reads the v2 and v3 signatures; JAR signing (v1), which apksigner adds unless told not to, would add
   files. With another version of apksigner, check its result with step 6 before publishing. The key and its password
   stay with the maintainer: they never go to CI, a pull request or anyone else.
6. **Check the signed APK**:

   ```sh
   apksigner verify --print-certs goze-X.Y.apk
   python scripts/verify-signed-apk.py goze-X.Y.apk goze-X.Y-unsigned.apk
   ```

   The script has to end with PASS: without its signature block the signed APK is the gate's APK, byte for byte. It
   prints the SHA-256 of the signer's certificate, which has to be the same for every release. Then install the signed
   APK on a phone or emulator without a debug build of Goze: Android does not update an app with an APK signed by
   another key.
7. **Publish** a GitHub release for the tag with `goze-X.Y.apk`, `goze-X.Y.cdx.json` and a `SHA256SUMS` of both. Its
   notes are the version's section of `CHANGELOG.md` and the certificate's SHA-256.
8. **F-Droid**: the recipe names the release APK in `Binaries:` and the certificate in `AllowedAPKSigningKeys:`. F-Droid
   builds the tag on its own server, puts the signature of the release APK on its build and publishes the release APK
   only if the signature then verifies, that is, only if its build is the same, byte for byte.

## Checking a release

Anyone can check that the APK of a release is the one GitHub Actions built from the tag:

```sh
python scripts/verify-signed-apk.py goze-X.Y.apk --out goze-X.Y-unsigned.apk
gh attestation verify goze-X.Y-unsigned.apk --repo gozeoffline/app --source-ref refs/tags/vX.Y
apksigner verify --print-certs goze-X.Y.apk
```

The script takes the signature block out, writes what is left and prints its SHA-256 and the certificate's. The GitHub
CLI then checks that GitHub Actions built exactly that file from the tag. The script does not check the signature
itself: `apksigner verify` does, and so does Android when it installs the APK.
