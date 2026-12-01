# Nova VPN

Nova VPN is an Android VPN client project.

## Current scope
- Android app built with Kotlin and Jetpack Compose
- Ethio telecom profile workspace
- User-managed, authorized VPN server profiles
- Configuration validation and connection status UI
- Android VpnService foundation

## Important
The app does not create free mobile data or bypass carrier billing. A VPN tunnel still requires a reachable server and an internet connection. Only use network access methods and VPN endpoints you are authorized to use.

## Build
Open this project in Android Studio with Android Gradle Plugin support, allow Gradle sync, then run the `app` configuration on an Android device.

The initial scaffold contains the UI and Android VPN service declaration. A working tunnel requires a configured VPN protocol and a server you control or are authorized to access.
