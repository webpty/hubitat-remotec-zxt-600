# Remotec ZXT-600 AC Switch for Hubitat

A Hubitat driver that turns a Remotec ZXT-600 into a plain on/off switch for an air conditioner. The unit learns two codes from the air conditioner's own remote, one for On and one for Off, so there is no code library to search.

<img src="pictures/learn.png" width="785" alt="The driver's page in Hubitat, with the buttons Learn Off, Learn On, Off and On, and the result: OFF learned OK">

- **On** sends the code you taught it: mode, temperature, fan and quiet mode, if the remote sends them together.
- **Off** sends the off code.
- **Learn On** and **Learn Off** teach the unit each code, as many times as you like.
- **Learning** shows the result in plain words.

In Apple Home it is a normal switch.

<img src="pictures/apple-home.png" width="166" alt="The air conditioner in Apple Home, switched on">

## What you need

- A Remotec ZXT-600 that has joined your hub.
- Hubitat 2.5.3 or later, the version the driver was tested on. On older versions, a hub that has run for a few months without a restart can stop any driver with "generates excessive hub load".
- The air conditioner's own remote.

## Install

**With Hubitat Package Manager**

1. Choose **Install**, then **From a URL**.
2. Paste this URL:

```
https://raw.githubusercontent.com/webpty/hubitat-remotec-zxt-600/main/packageManifest.json
```

**By hand**

1. Copy all the text of [remotec-zxt-600-ac-switch.groovy](remotec-zxt-600-ac-switch.groovy).
2. On the hub, open **Drivers Code**. If it is missing, turn on **Show advanced/developer options** in **Settings**.
3. Press **Add Driver**, paste the text and press **Save**.

## Choose the driver

1. Open **Devices**, then the air conditioner, then **Device Info**.
2. Write down the current **Type**, in case you want to go back.
3. Under **Type**, choose **Remotec ZXT-600 AC Switch** and save.

<img src="pictures/choose-driver.png" width="265" alt="The Type field in Hubitat, set to Remotec ZXT-600 AC Switch">

The device stops being a thermostat, so rules that use its temperature or mode stop working.

## Teach it On and Off

Hold the remote 1 to 3 cm from the middle of the unit's dark strip.

1. Set the remote to the mode, temperature and fan you want, then turn the remote off.
2. Press **Learn On** and wait for the steady green light.
3. Hold the remote's power button until the light flashes green twice. **Learning** says "ON learned OK".
4. Leave the remote on and press **Learn Off**. Wait for the steady green light, then hold the power button again.
5. Press **Off**, then **On**, and watch the air conditioner.

If the light flashes red twice, the unit could not read the remote. Try again.

### If the remote forgets quiet mode when it is turned off

Most air conditioner remotes send all their settings with every press, so another button can teach On:

1. Turn the remote on, set quiet mode, and set the temperature one degree below the one you want.
2. Press **Learn On** and wait for the steady green light.
3. Tap **temp +** once.
4. Teach Off as above.

## What Learning says

| Learning | What to do |
| --- | --- |
| Learning ON, aim the remote | Wait for the steady green light, then press the remote's button. |
| ON learned OK | The code is saved in the unit. |
| ON failed, try again | The reason is in **Logs**. |
| No answer from the unit | Check that the unit has power, that its cable works and that it is in range. |
| Finish Learn ON first | The unit is waiting for the On code. Press **Learn On** and finish that one. |
| Memory full | The unit has no room left for codes. |

The same messages exist for OFF.

## Good to know

- **No confirmation:** the hub shows On or Off as soon as it sends the code. The unit does not say whether the air conditioner reacted, and the hub cannot see the original remote being used.
- **USB or batteries:** the unit keeps the power mode it had when it joined the hub. If it joined on USB it is always awake, and batteries then last only a few days. If it joined on batteries it reacts one or two seconds late, on USB too.
- **Logs:** every press has its own line. **Debug messages in Logs**, under **Preferences**, shows more.

## What has been tested

Five ZXT-600 units on a Hubitat C-8 Pro, version 2.5.3.161.

Not confirmed: units that joined with Z-Wave security, and units in battery mode.

## Going back to the original driver

1. Under **Type**, choose the driver you wrote down and save. The one built into Hubitat is **Remotec Z-Wave-to-AC IR Extender ZXT600**.
2. If **Device Data** shows `previousLibraryCode`, enter that number as the code in the original driver and save.
3. Press **Configure**.

If you come back to this driver later, teach it On and Off again.

## Changes and licence

The changes are in [CHANGELOG.md](CHANGELOG.md). The licence is [MIT](LICENSE): anyone may use, change and share the driver, and it comes with no warranty.
