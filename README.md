# CarLeveller

An Android app for parking a car so its roof-top tent is flat. It reads tilt over Bluetooth from a
WitMotion WT9011DCL-BT50 sensor. Needs Android 8 or newer.

Unofficial: not made or endorsed by WitMotion. The app has no internet access; see the
[privacy policy](PRIVACY.md).

## Using it

1. Download the APK from [Releases](https://github.com/kaise123/CarLeveller/releases/latest) and install
   it (Android asks you to allow installs from your browser). Open it and follow the four setup steps. No sensor to hand? Turn on demo mode.
2. Put the sensor on the tent base, label up, the same way round each time. One short press of its
   button turns it on, and the app connects by itself.
3. Move the car until the display is green and says **LEVEL**.

The drawings show the car from its right side (pitch) and from the front (roll). In the front view the
car's left side is on your right, as if you were standing in front of it.

| Display | Meaning |
|---|---|
| Green, OK | Inside your OK zone |
| Amber, Close | Outside it, but within the amber limit |
| Red, Adjust | Beyond the amber limit |
| Moving | The sensor is being shaken or turned; wait for it to settle |
| No signal | Nothing received for a second, so old angles are removed |
| Check sensor position | The sensor is not the way up that its mounting type expects |

**Wheel heights:** enter the wheelbase and track width under Settings, Vehicle profile, then turn on
*Show wheel heights*. The highest wheel stays where it is and the others show how far to raise them.
Suspension moves as the car is raised, so use the live angle as the final check.

## Calibration

The sensor measures against gravity, so it knows level without being told. Calibration only removes
small errors in the sensor or its mounting, and is done once.

- **Known level:** put it on something level and press the button.
- **Two-way:** works on any surface. Measure, turn the sensor (or the car, if the sensor is fixed to
  it) half a turn on the same spot, and measure again.

Mounting types: *Placed by hand*, *Fixed, flat* (label up), *Fixed, upside down* (label down, under
the tent or rack) and *Fixed, any angle*. Each keeps its own direction, calibration and offset.
*Fixed, any angle* has to be calibrated before it shows anything.

### If another app has used the sensor

The app's calibration is kept on the phone, but the sensor also has zero points of its own (registers
`0x05`-`0x07` and `0x79`-`0x7A`), which other apps can change. CarLeveller remembers them, compares
them on each connection, and offers to put them back if they differ.

Settings, *Saved calibrations* keeps named copies of the mounting type, direction, calibration, offset
and zero points. A copy can only be restored to the sensor it came from. Copies are stored in the app,
so uninstalling it deletes them.

## Battery, charging and temperature

Battery level uses WitMotion's published voltage table, so it moves in steps. The temperature is the
sensor's own, not the air's. No charging signal is documented for this sensor, so **charging is
estimated from voltage changes** and can be late or unknown. The sensor's red light is the reliable sign.

## Sensor settings

On each connection the app checks these and writes only what differs:

| Setting | Register | Value |
|---|---|---|
| Algorithm | `0x24` | 1, 6-axis (ignores the magnetometer, which a car disturbs) |
| Vibration filter | `0x1F` | 6, 5 Hz |
| Output rate | `0x03` | 6, 10 Hz |
| Orientation | `0x23` | 0, horizontal |

Advanced shows what the sensor reported back.

## Building

Needs JDK 17 and the Android SDK (platform 37.0, build tools 36.0.0). Put the SDK path in
`local.properties` as `sdk.dir=...`, then:

```
gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk` and screenshots of every screen to
`app/build/screenshots`.

For Google Play, `gradlew.bat bundleRelease` followed by `tools/sign-release.ps1` makes a signed
`app/build/CarLeveller-release.aab`. The listing text and graphics are in [store](store/listing.md).

If Gradle reports `Unable to establish loopback connection`, add
`-Djdk.net.unixdomain.tmpdir=C:/some/short/folder` to `JAVA_TOOL_OPTIONS`.

Protocol sources: [BLE 5.0 protocol](https://wit-motion.gitbook.io/witmotion-sdk/ble-5.0-protocol/bluetooth-5.0-communication-protocol),
[standard registers](https://wit-motion.gitbook.io/witmotion-sdk/wit-standard-protocol/wit-standard-communication-protocol),
[official samples](https://github.com/WITMOTION/WitBluetooth_BWT901BLE5_0).

## License

[MIT](LICENSE)
