# Privacy Policy for UMBRA

**Effective Date:** December 4, 2026  
**Developer:** Showden (`krishkumarcodes@gmail.com`)  
**Repository:** [krishkumarcodes/UMBRA-Secret-Gallery](https://github.com/krishkumarcodes/UMBRA-Secret-Gallery)

---

## 1. Summary

UMBRA is a **100% offline, open-source** Android media vault and gallery. UMBRA does **not** collect, store, transmit, sell, or share any personal information, usage analytics, crash diagnostics, advertising IDs, or media files.

## 2. Zero Network Access

UMBRA is engineered to operate strictly offline:

- `android.permission.INTERNET` and `android.permission.ACCESS_NETWORK_STATE` are explicitly removed from the Android manifest (`tools:node="remove"`).
- Cleartext traffic is disabled (`android:usesCleartextTraffic="false"`), and a deny-all `network_security_config.xml` policy is enforced.
- Automatic Android cloud backups are disabled (`android:allowBackup="false"`).
- The application contains zero third-party analytics, tracking SDKs, telemetry, or advertisements.

## 3. Permissions & How They Are Used

| Permission | Purpose |
| :--- | :--- |
| **Zero Network / Storage / Camera Permissions** | `INTERNET`, `ACCESS_NETWORK_STATE`, `CAMERA`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`, and `ACCESS_MEDIA_LOCATION` are explicitly stripped via `tools:node="remove"` and verified at build time. Media import uses Android Photo Picker / SAF, and optional camera capture launches the device camera app via `FileProvider`. |
| **Notifications** *(optional, runtime)* | Used solely on-device to display background progress during large media imports (without exposing filenames on the lock screen). |
| **Vibration** | Used solely for local tactile feedback on the scrambled PIN keypad and controls. |

No data accessed through these permissions ever leaves your device.

## 4. On-Device Storage & Security

- All imported photos, videos, GIFs, thumbnails, and metadata stay in private app-scoped internal storage excluded from cloud auto-backup.
- **Shield Storage (Default ON)** stores media using opaque 32-hex identifiers inside sharded private segments and streams a 64 KB header scramble on read/write.
- When **Encrypt files (AES-256-GCM)** is enabled, media files are encrypted locally using **AES-256-GCM** with keys managed by the **Android Keystore**, and PIN verification uses salted **PBKDF2** hashes.
- Uninstalling UMBRA permanently deletes all private vault contents on the device unless you have manually exported files or created a local `.umbra` backup beforehand.

## 5. Third-Party Services

UMBRA does not integrate with any external servers, cloud services, or third-party data processors.

## 6. Contact

If you have questions about this Privacy Policy, contact:

- **Email:** [krishkumarcodes@gmail.com](mailto:krishkumarcodes@gmail.com)
- **GitHub:** [@krishkumarcodes](https://github.com/krishkumarcodes)
