# Google Play listing

Answers describe version 1.2. Check them again if the app ever gains internet access, adverts or payments.

## Store text

**App name** (30 max): CarLeveller

**Short description** (80 max): Park your car so its roof-top tent is level, using a Bluetooth tilt sensor.

**Full description** (4,000 max):

```
Park so your roof-top tent is flat. CarLeveller shows how far your car is tilted, in large figures you can read at a glance while someone guides you in.

REQUIRES A SENSOR
CarLeveller needs a WitMotion WT9011DCL-BT50 Bluetooth tilt sensor, sold separately. It does not use the phone's own sensors. You can try every screen without one by turning on demo mode.

EASY TO READ
• Side and front views of the car and tent, tilting as you move
• Green, amber and red, always with words as well
• Simple directions such as "Nose high" or "Left side low"
• Portrait and landscape, and the screen stays on

NO CALIBRATION EVERY TRIP
• The sensor measures against gravity, so it already knows level
• Optional one-off calibration, including a method that needs no level surface
• Place the sensor by hand, or fix it flat, upside down or at any angle
• Save calibrations and restore them later

SET IT UP YOUR WAY
• Choose how level is level enough, separately for pitch and roll
• Add a fixed offset to match your tent
• Enter your wheelbase and track width to see how far to raise each wheel

LOOKS AFTER THE SENSOR
• Configures it and reconnects automatically
• Shows battery level, temperature and an estimated charging state
• Advanced view with the raw readings

PRIVATE
No internet access, accounts, adverts or tracking. Your settings stay on your phone.

Readings are a guide. Do not watch the screen while driving: ask a passenger, or stop to check. Always secure the car, and use proper levelling ramps or blocks.

Unofficial app, not made or endorsed by WitMotion. WitMotion and WT9011DCL are names belonging to their owner.
```

**Release notes** (500 max):

```
First release on Google Play.
```

**Category:** Auto & Vehicles. **Price:** Free (a free app cannot later be changed to paid).
**Contact email:** yours; it is shown publicly. **Website:** https://github.com/kaise123/CarLeveller
**Privacy policy:** https://github.com/kaise123/CarLeveller/blob/main/PRIVACY.md

## Graphics

In `store/graphics`: `icon.png` (512 x 512), `feature-graphic.png` (1024 x 500) and five phone screenshots
(1080 x 1920, one landscape). The tests draw them, so after changing a screen run the tests and then
`python tools/store-graphics.py`.

## App content answers

| Form | Answer |
|---|---|
| Ads | No |
| App access | All functionality is available without special access. Add the reviewer note below if there is room |
| Content rating | Utility. No to violence, sexual content, language, drugs, gambling, user interaction, location sharing and purchases |
| Target audience | 18 and over, as it is for drivers. Not designed for children |
| Data safety: collects or shares user data? | No. Everything is processed on the phone |
| Advertising ID, if asked | Not used |
| Government, financial or health app, if asked | No |

Reviewer note:

> The app works with a Bluetooth tilt sensor. To review it without one, turn on "Demo mode" on the first
> setup screen, press Next through the setup, and every screen works with simulated readings.

## Closed test invitation

> I'm testing CarLeveller, an app that helps you park with a roof-top tent level. Please join with this
> link, install it, and stay opted in for at least 14 days: [link]. No sensor needed: turn on demo mode in
> the first setup step. Please open it a few times during the test and tell me about anything confusing or broken.
