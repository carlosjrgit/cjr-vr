# Security Policy

## Supported Versions

Security fixes are applied to the latest release on the `main` branch.

| Version | Supported |
| --- | --- |
| `1.0.x` (latest) | Yes |
| `< 1.0.0` | No |

## Reporting a Vulnerability

Please **do not** report security vulnerabilities, exploits, or sensitive credentials in public GitHub Issues or Pull Requests.

Use **GitHub Private Vulnerability Reporting** under the repository's **Security → Advisories → Report a vulnerability** tab (when enabled by the maintainer).

Include as much detail as possible:
- Description of the issue and affected component/file
- Reproduction steps or proof of concept
- Expected impact and affected Android version / device model

## Security Architecture Notes

- **Offline-first & Zero Telemetry:** CJR VR contains no analytics, ads, trackers, or external internet endpoints. Network access is used exclusively for user-configured local SMB/NAS shares and optional mDNS discovery on the LAN.
- **Data Isolation:** `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, and Android 12+ `data_extraction_rules.xml` exclude `vr180/connections.json` from cloud backup and device-to-device transfer.
- **Credential Storage:** Saved SMB credentials are stored in the app's private directory (`filesDir/vr180/connections.json`), protected by Android UID sandboxing on non-rooted devices. On rooted devices, root processes can read app-private files.
- **Input & Resource Guards:**
  - Playback URIs are restricted strictly to `smb://` and `content://` (`RoutingDataSource`).
  - Relative SMB paths and local sidecar filenames are validated against path traversal (`..`, `.`), separators, drive prefixes, and control characters (`SecurityGuards`).
  - External sidecar JSON (`256 KB`) and SRT subtitle (`4 MB`, max `20,000` cues) reads are size-bounded to prevent memory exhaustion.

## Recommended GitHub Repository Settings

Maintainers should enable the following protections in repository settings:
- Two-Factor Authentication (2FA) on the maintainer account
- Secret Scanning & Push Protection
- Dependabot Alerts & Dependabot Security Updates (configured via `.github/dependabot.yml`)
- Private Vulnerability Reporting
- Branch Protection / Rulesets on `main` (require CI pass, block force pushes)
