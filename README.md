# Mimi

Mimi is an Android chat app prototype for Pixel 9a. It combines a local
llama.cpp inference engine with web retrieval through the DuckDuckGo API.

## Current configuration

- Android app with a simple chat UI and GGUF model picker
- Pixel 9a / `arm64-v8a`
- NDK-built llama.cpp native library
- Qwen3.5-4B, initially using the `Q4_K_M` GGUF quantization
- GPU inference requested through Vulkan; OpenCL can be enabled instead
- DuckDuckGo Instant Answer API as the web information source for RAG
- Optional Thinking panel showing search results and source URLs
- Release signing configured through environment variables or Gradle properties
- GitHub Actions with a GitHub-hosted `ubuntu-latest` runner

The model itself is not included in this repository because GGUF files can be
large and have separate licenses. Select a compatible Qwen3.5-4B `Q4_K_M` GGUF
file in the app's model picker. The app copies it into its private `models`
directory before loading it.

## Prerequisites

- JDK 17
- Android SDK 36
- Android NDK `29.0.13113456`
- CMake `3.31.6`
- A host C/C++ compiler for llama.cpp's Vulkan shader generator
- Pixel 9a or another arm64 Android device for on-device testing

llama.cpp is downloaded by CMake `FetchContent` at the pinned revision
`9835ebd03ce75497e8c6ab04397d1ef4a5c47ebe`; it is not stored in Git.

## Build a debug APK

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

## GPU backend

The default Gradle configuration enables Vulkan and disables OpenCL:

```properties
mimi.vulkan=ON
mimi.opencl=OFF
```

To try OpenCL instead, use:

```properties
mimi.vulkan=OFF
mimi.opencl=ON
```

These can also be supplied on the command line:

```bash
./gradlew :app:assembleDebug -Pmimi.vulkan=OFF -Pmimi.opencl=ON
```

GPU support depends on the llama.cpp revision, Android NDK, device drivers, and
backend build. The native loader checks for a GPU/integrated-GPU backend and
reports an error instead of silently claiming GPU inference when none is
available. Actual on-device validation is still required.

## RAG and Thinking mode

The app calls the DuckDuckGo Instant Answer API over HTTPS. This is a web
search/information source, not a vector database or a full web-page crawler.
Network access is required for RAG; local LLM inference itself remains on the
device.

When **Thinking** is enabled, the app shows the retrieved search results and
source URLs/snippets. It does not expose a model's private internal reasoning.

## Release signing

Release signing values are read from Gradle properties or environment
variables. Do not commit the keystore, passwords, or key material.

For local signing, use the script below. It reads the ignored
`.mimi-release/signing.properties` file directly, so passwords and key material
do not need to be pasted into a terminal or chat:

```bash
./scripts/build-local-release.sh
```

The script uses `.mimi-release/mimi-release.p12` when present, or decodes
`MIMI_RELEASE_STORE_FILE_BASE64` into a temporary directory. JDK 17 and the
Android SDK/NDK/CMake components must be installed locally. The script then runs
`./gradlew :app:assembleRelease --no-daemon` and verifies the resulting APK with
`apksigner` when available. Keep the keystore and its password backed up
securely: the same key is required for future app updates.

To supply the values manually instead, use a local PKCS12 or JKS keystore:

```bash
export MIMI_RELEASE_STORE_FILE=/path/to/mimi-release.p12
export MIMI_RELEASE_STORE_PASSWORD='<store-password>'
export MIMI_RELEASE_KEY_ALIAS='<key-alias>'
export MIMI_RELEASE_KEY_PASSWORD='<key-password>'
./gradlew :app:assembleRelease
```

The `verifyReleaseSigning` task makes `assembleRelease` fail with a clear error
when these values are missing. The same values can be supplied as Gradle
properties instead of environment variables.

GitHub Actions secrets are text values, so the workflow expects the keystore as
base64 in `MIMI_RELEASE_STORE_FILE_BASE64`. It decodes that value into the
runner's temporary directory before calling Gradle. Configure these Actions
secrets instead of `MIMI_RELEASE_STORE_FILE`:

- `MIMI_RELEASE_STORE_FILE_BASE64`
- `MIMI_RELEASE_STORE_PASSWORD`
- `MIMI_RELEASE_KEY_ALIAS`
- `MIMI_RELEASE_KEY_PASSWORD`

For the manually configured workspace key, open `.mimi-release/signing.properties`
and copy its values into the corresponding GitHub repository Actions secrets.
That directory is ignored by Git; never commit or paste the key material into
chat.

## GitHub CLI / Actions APK build

The workflow supports `workflow_dispatch` with an `apk_type` input of `debug`,
`release`, or `both`. After the workflow is available in the repository, use
GitHub CLI from the current branch:

```bash
# Debug APK
gh workflow run android.yml --ref "$(git branch --show-current)" -f apk_type=debug

# Signed release APK (requires the repository secrets below)
gh workflow run android.yml --ref "$(git branch --show-current)" -f apk_type=release

# Both APKs
gh workflow run android.yml --ref "$(git branch --show-current)" -f apk_type=both

# Check runs and download artifacts
gh run list --workflow android.yml --limit 5
gh run view <run-id>
gh run download <run-id> --name mimi-debug-apk --dir ./artifacts
```

A new workflow may need to be merged into the repository's default branch
before GitHub Actions can dispatch it. Do not push signing material to the
repository.

## GitHub-hosted runner

`.github/workflows/android.yml` uses `runs-on: ubuntu-latest`. The workflow
installs JDK 17 and the Android SDK/NDK/CMake components listed above. A host
C/C++ compiler is also used by llama.cpp's Vulkan shader generator. The signed
release build uses these repository secrets:

- `MIMI_RELEASE_STORE_FILE_BASE64`
- `MIMI_RELEASE_STORE_PASSWORD`
- `MIMI_RELEASE_KEY_ALIAS`
- `MIMI_RELEASE_KEY_PASSWORD`

## Validation status

This checkout was created in an environment without an Android SDK, NDK, or
Java/Gradle installation. The project has not been APK-built or tested on a
physical Pixel 9a here. The UI, RAG client, NDK integration, GPU backend
selection, and release-signing configuration are provided as the initial
implementation and require on-device validation.

See `THIRD_PARTY_NOTICES.md` for the llama.cpp attribution and MIT license.
