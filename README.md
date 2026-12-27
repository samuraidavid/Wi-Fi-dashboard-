# SHIELD RADAR

A local-only native Android network security and Wi-Fi device monitoring application built with **Kotlin**, **Jetpack Compose**, **Room**, and **DataStore**.

- **Package ID:** `com.shieldradar.app`
- **Primary Target Device:** OPPO A6s Pro (Android 16+)
- **Primary Router:** TP-Link TL-WR840N V5 (2.4 GHz)
- **Privacy:** 100% local storage — zero cloud uploads, zero ads, zero trackers, zero router password storage.

## Core Principles

1. A device connected to Wi-Fi is **not** necessarily a person. Shield Radar never claims to detect human beings.
2. An unknown device is simply unapproved in your local inventory — never automatically labeled malicious.
3. Initial seeded records (`OPPO-A6s-Pro` at `192.168.0.101`, `Arfan` at `192.168.0.103`) are marked **Trusted / Offline / Unverified** until confirmed by a live scan.
4. MAC addresses, hostnames, distances, and coordinates are **never fabricated**.

## Setup & Installation (Physical Device)

1. Build the debug APK via `./gradlew :app:assembleDebug` (or export APK from AI Studio).
2. Install onto your **OPPO A6s Pro** (Android 16+): enable *Install unknown apps* if sideloading, then open **Shield Radar**.
3. On the **Dashboard**:
   - Check the explicit network-authorization box confirming you own or are authorized to monitor the connected Wi-Fi.
   - Tap **Grant Permissions** to allow `ACCESS_FINE_LOCATION` (required by Android to read the SSID and check Wi-Fi RTT availability), `NEARBY_WIFI_DEVICES`, and `POST_NOTIFICATIONS`.
4. To enable continuous monitoring, tap **Monitor** (uses a `connectedDevice` foreground service with a visible ongoing notification). For reliable 1-minute cadence on OPPO ColorOS, consider setting app battery usage to *Unrestricted*.

## TP-Link TL-WR840N V5 Router Integration

Stock firmware on the **TP-Link TL-WR840N V5** does **not** expose a documented local REST API, SNMP, SSH, Telnet, or plain-text DHCP export button. Shield Radar never scrapes router login pages or stores administrator passwords.

To import your DHCP client list:
1. Open your phone browser connected to Wi-Fi and visit `http://192.168.0.1` (or `http://tplinkwifi.net`).
2. Sign in directly in the browser and open **DHCP → DHCP Clients List**.
3. In **Shield Radar → Router Integration**, use **Manual Entry**, **Import JSON**, or **Import CSV** (uses Android's zero-permission file picker).
   - JSON example: `[{"name":"Laptop","ip":"192.168.0.105","mac":"AA:BB:CC:DD:EE:FF","lease":"02:00:00"}]`
   - CSV example: `name,ip,mac,lease`
4. Manual imports are always badged as **Manual DHCP Import** — never reported as live router scans.

## Android & Hardware Limitations

- **No ARP table access:** Modern Android blocks `/proc/net/arp`, so MAC addresses are shown only when legitimately supplied (e.g., manual DHCP import).
- **Probe blocking:** Some devices ignore ICMP ping/TCP probes, and AP isolation hides neighbor devices. A missed probe does not prove physical absence.
- **Logical Radar Topology:** Labeled **"Network Topology — Not Physical Location"**. Node positions reflect trust state only.
- **Wi-Fi RTT (802.11mc):** Checked dynamically at runtime via `PackageManager.FEATURE_WIFI_RTT` and `WifiRttManager.isAvailable`. Stock TL-WR840N V5 routers do not advertise 802.11mc/FTM, so RSSI is never converted to fake distance.
- **Background Monitoring:** Android 16+ Doze and OEM battery savers may delay 1-minute foreground-service scans when the screen is off.

## Screens Included (12)

1. Splash Screen
2. Main Dashboard
3. Network Scanner
4. Radar / Network Topology (with Wi-Fi RTT check)
5. Device Inventory
6. Device Details
7. Unknown Device Alerts
8. Scan History
9. Router Integration
10. Settings
11. Permissions Guide
12. About & Privacy

## Verification & Testing Matrix

| Scenario | Verified in JVM / Robolectric | Tested on Physical Hardware |
|---|---|---|
| Wi-Fi connected / disconnected dashboard states | Yes (`NetworkLogicTest`) | Pending physical device |
| No network / runtime permission state | Yes (`NetworkLogicTest`) | Pending physical device |
| Router unavailable / TP-Link TL-WR840N V5 unsupported API | Yes (`ShieldRadarRobolectricTest`) | Pending physical router |
| Device responding to discovery (seed → confirmed online) | Yes (`DeviceClassifierTest`) | Pending live LAN scan |
| Device not responding (marked offline honestly) | Yes (`DeviceClassifierTest`) | Pending live LAN scan |
| Trusted device (never triggers unknown alert) | Yes (`DeviceClassifierTest`) | Pending live LAN scan |
| Newly discovered unknown device classification | Yes (`DeviceClassifierTest`) | Pending live LAN scan |
| Repeated discovery alert deduplication | Yes (`DeviceClassifierTest`) | Pending live LAN scan |
| All 3 alert sensitivity modes (Confirmed / All / Badge only) | Yes (`DeviceClassifierTest`) | Pending live notification |
| JSON & CSV DHCP import validation | Yes (`NetworkLogicTest`) | Pending SAF picker on device |
| Wi-Fi RTT runtime check fallback notice | Yes (`ShieldRadarRobolectricTest`) | Pending OPPO A6s Pro |
| Foreground monitoring start / manual stop / OS kill | Code implemented | Pending OPPO A6s Pro / Android 16+ |
| App restart / Room persistence | Seed schema verified | Pending physical device |

*Note: Physical-device testing on the OPPO A6s Pro and TP-Link TL-WR840N V5 has not been executed from the cloud build container because no physical hardware or ADB emulator is attached.*
