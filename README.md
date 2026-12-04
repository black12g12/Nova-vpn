# Nova VPN

Nova VPN is an Android VPN client built with Kotlin and Jetpack Compose.

## Current features
- Android VPN permission flow
- Official WireGuard Android tunnel library using the userspace backend
- Import and parse a WireGuard `.conf` file
- Connect and disconnect controls
- Live tunnel state callback
- Received/sent traffic counters with manual refresh and an automatic read after connecting
- Save, load, replace, and delete non-secret server profile metadata locally
- Local validation of server hostname/IP, port, protocol, and transport
- Unit tests for profile validation
- GitHub Actions workflow for Android unit tests and debug APK builds

## Create your own WireGuard server

Nova VPN currently runs the Android client tunnel. A working VPN also needs a separate, internet-reachable server. The Android app cannot turn the phone into a public VPN server by itself.

This repository now includes a starter bootstrap script for a single-client WireGuard server on Ubuntu/Debian:

1. Create or rent an Ubuntu/Debian VPS with a public IPv4 address. A free-tier VM may be available from some providers, but availability, identity checks, payment-card requirements, and bandwidth limits vary.
2. Open the provider firewall/security group for the chosen UDP port (default `51820`). If UFW is active, the script adds its UDP rule.
3. Copy `server/nova-wireguard-server.sh` to the VPS.
4. Run it as root: `sudo bash nova-wireguard-server.sh YOUR_PUBLIC_IPV4`
5. The script installs WireGuard, creates server and client keys, configures IP forwarding/NAT, starts `wg-quick@wg0`, and writes the client config to `/root/nova-client.conf`.
6. Transfer `/root/nova-client.conf` securely to the Android phone and import it into Nova VPN.

**Keep `/root/nova-client.conf` private.** It contains the client private key. Never paste it into public chats or commit it to GitHub. The server script refuses to overwrite an existing WireGuard configuration.

This bootstrap script is an initial single-client setup for Ubuntu/Debian with a public IPv4 endpoint. It does not create a free VPS account or bypass provider/network charges. The server must remain online and reachable for the VPN to work.

## Connect using an existing server
1. Obtain a valid WireGuard configuration from a VPN server you own or are authorized to use.
2. Open Nova VPN and import the `.conf` file.
3. Tap Connect and approve Android's VPN permission prompt.
4. Confirm a recent peer handshake and received traffic; tunnel state UP alone does not prove internet connectivity.
5. Tap Disconnect to stop the tunnel.

The imported WireGuard configuration is held in memory only. Nova VPN does not write its private key to the profile metadata store. Do not share your `.conf` file because it contains credentials.

## Privacy and storage
- Saved profile metadata is stored locally using Android SharedPreferences.
- Private keys, passwords, and certificates are not stored by the profile metadata store.
- Imported WireGuard configuration remains in memory and is not persisted by this app.
- Android's VPN permission prompt is required before a tunnel can start.

## Current limitations
- The WireGuard connection path is implemented, but a successful Android build and real-device connection test are still unverified.
- OpenVPN is currently profile metadata only; its tunnel engine is not integrated.
- A VPN requires an active internet connection and a reachable server with valid credentials.
- This app does not generate free mobile data, evade carrier billing, or unlock carrier-sponsored access.
- The Android app does not yet provision cloud servers or generate a complete client config inside its UI; the server bootstrap script is the first self-hosting step.
- A profile's hostname and port fields are metadata; the actual WireGuard connection uses the imported `.conf` file.

## Build

Every push to `main` triggers the Android CI workflow, which runs unit tests, assembles the debug APK, and uploads `nova-vpn-debug-apk` if the build succeeds.
Open the project in Android Studio, allow Gradle sync, then run the `app` configuration on an Android device. GitHub Actions also runs unit tests and builds a debug APK on pushes to `main`. Successful workflow runs upload `nova-vpn-debug-apk` as an artifact for 7 days.

## Next development steps
1. Verify the WireGuard engine builds and connects on a real Android device.
2. Add secure encrypted storage for imported configuration, backed by Android Keystore, only if persistent credential storage is needed.
3. Add richer peer diagnostics, including latest handshake information.
4. Integrate an OpenVPN engine separately.
