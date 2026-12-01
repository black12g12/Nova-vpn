# Nova VPN

Nova VPN is an Android VPN client project built with Kotlin and Jetpack Compose.

## Current features
- Ethio telecom profile workspace
- WireGuard and OpenVPN profile metadata
- Local validation of server hostname/IP, port, protocol, and transport
- Save, load, replace, and delete profiles on the device
- Profile metadata stored in Android SharedPreferences
- Basic unit tests for profile validation
- Android `VpnService` declaration and service foundation

## Privacy and storage
- Only profile metadata is stored locally.
- Private keys, passwords, and certificates are not stored by this profile store.
- A future credential store must use Android Keystore-backed encryption.

## Current limitations
- Profile validation checks the entered fields only. It does not test whether a server is online.
- No VPN protocol engine is integrated yet, so the app cannot establish a tunnel.
- A VPN requires an active internet connection and a server you own or are authorized to use.
- This app does not generate free mobile data, evade carrier billing, or unlock carrier-sponsored access.

## Build
Open the project in Android Studio, allow Gradle sync, then run the `app` configuration on an Android device.

## Next development steps
1. Integrate a maintained VPN protocol implementation.
2. Add real connection state and server reachability checks.
3. Add import/export for supported configuration files without exposing private keys.
4. Add encrypted credential storage backed by Android Keystore.
