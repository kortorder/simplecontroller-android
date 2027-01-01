# Simple Controller for Android

Create a controller that fits your reach. Try moving with one finger, steering while accelerating or aiming while firing. In **Practice**, you can try the buttons, sticks and touchpads without connecting a game.

**Android community preview 0.25.0-preview11 (build 33)** · Android 7 or newer. This is a prerelease. Physical Android gameplay still needs testing.

[Download the Android APK](https://github.com/kortorder/simplecontroller-android/releases/download/v0.25.0-preview11/SimpleController-Android-0.25.0-preview11.apk) · [Release and checksums](https://github.com/kortorder/simplecontroller-android/releases/tag/v0.25.0-preview11) · [Setup FAQ](FAQ.txt) · [Beginner video • 3:30](https://github.com/kortorder/simplecontroller-android/raw/refs/heads/main/videos/Simple-Controller-Beginner-Guide.mp4) · [iPhone app](https://github.com/kortorder/simplecontroller-ios)

## Get started

1. Download **SimpleController-Android-0.25.0-preview11.apk** on your Android phone. Open the download and follow Android’s installer prompts. If asked, allow the app you used to open the APK to install it. You can switch that permission off afterward.
2. To update an earlier signed community preview, install over it to keep your saved data. The original Android app has a different identity and its own profiles. The two apps can be installed side by side.
3. New installations open an eight-page picture guide. Use **Support** in **Bridge menu** or **All controls** to replay it, find the receiver and see setup steps. Existing installations keep their profiles.
4. Select **Bridge menu → Practice on this phone**. Then open **All controls → Profiles → Game starters**. Choose a starter to make an editable copy. **Use standard controller** opens the original layout.

| Starter | What to try |
| --- | --- |
| Shooter, Racing, Sports or Open World | Start with the main game controls. Open **Menus** for the D-pad and navigation. |
| Palworld | Use **Play** for movement and combat, **Pals** for selection and **All keys** for the full button set. |
| [One-finger demo](profiles/One-finger-demo.md) | Lock aim, press Y while focused, triple-tap to repeat and steer with one finger. Both **Walk** and **Drive** include menu controls and a D-pad. |

Button assignments depend on the game. The optional [older GTA 6 Prep sample](profiles/GTA-6-Prep.simplecontroller-profile.json) offers lower-left sticks, repeat at full forward and a direct aim-and-fire pad. See its [sample notes](profiles/GTA-6-Prep-Android.txt).

## Put controls within reach

New installations use compact menus. To switch an existing layout, tap **All controls → Use compact movable menus**. Choose **Use classic menus** to switch back.

- The open top menu stays fixed. Tap **−** on either menu to shrink it. Drag the floating circle to move it. Tap **☰** or **✎** to reopen. Hold **✎** to release all phone inputs while the bottom menu is folded.
- Drag the bottom menu by its **⠿** handle. Tap the handle to reset its position. Use **↕** or **↔** to switch between a column and a row. Positions are remembered separately in portrait and landscape.
- Tap **Edit**. Drag a control to move it, hold it to change its settings or use **Add** to make a new one. You can use the space near the edges and corners. Move or fold a menu if it covers a control. Use **Save** to keep your layout. **Page** changes the active page during play. **Stop** releases phone actions.
- **Camera Follow** works in Practice and with a connected Windows or Mac receiver. Open **All controls** to change the strength. The Pico connection uses gamepad inputs and leaves Camera Follow unavailable.

## Back up or import a layout

Open **All controls → Profiles → Export all profiles** before switching phones. Keep your original file. For an individual Android copy, hold the profile name and choose **Export to file**. Controls using new options can require Android profile format 18. These files work on Android build 33 or newer. The iPhone app through build 57 supports Android exports up to format 17. Keep an original iPhone copy for use on iOS.

To import, open **All controls → Profiles → Import profile file** and select the JSON file. Review any warnings. For one layout, choose a new name and tap **Import and load**. For multiple layouts, review the count and tap **Import all**. Existing profiles stay in place. Duplicate names receive an Imported suffix. Try the result in Practice before connecting.

Android can now import compatible native iPhone layout exports in formats 20–29. This makes Android copies. Saved iPhone presets, sensor recordings, calibrations and connection details stay on the original phone. Use a manual Touch Aim setup in the exported copy if a calibrated pad blocks import. Check button sizes, movement and any global Hold or Turbo settings again. Keep separate backups for each app.

## Choose a connection

Open **Bridge menu → Connection settings**, select a destination and use the matching steps below. Put the phone and receiver on the same trusted home network. A computer can use Ethernet. Avoid an isolated guest network.

| Destination | Setting on Android | Address and port |
| --- | --- | --- |
| Windows | **Windows / Mac receiver** | Computer IPv4 address and **42734** |
| Mac | **Windows / Mac receiver** | Computer IPv4 address and **42734** |
| Xbox Adaptive Controller | **Pico W / Xbox bridge (SCX2)** | Phone Pico Wi-Fi ID or IPv4 address and **42736** |
| Xbox with an Omni2 chair joystick | Same **SCX2** setting | Same phone Pico ID or IPv4 address and **42736** |

### Windows or Mac

[Download PC-Receiver.zip](https://github.com/kortorder/simplecontroller-android/raw/refs/heads/main/PC-Receiver.zip) on the computer, extract it, and follow the [receiver setup guide](receiver/README.md). Both setups use free software and Python 3.10 or later. Neither requires a Pico or adaptive controller. Leave the receiver window open and enter the address and port printed there.

- **Windows.** Use a 64-bit Intel/AMD computer and 64-bit Python. Install the archived ViGEmBus 1.22.0 virtual controller driver linked in the guide. Run **Setup-Windows-Receiver.bat** once, then **Start-Windows-Receiver.bat** when you play. The receiver supports gamepad, keyboard and mouse input.
- **Mac.** On macOS 13 or later run **Start-Mac-Receiver.command**. Follow the Accessibility instructions for the named launcher. The receiver maps left stick to WASD, right stick to mouse movement, LT to right-click and RT to left-click. Other buttons map to keys. Use **Configure-Mac-Receiver.command** to change them. The game must accept keyboard and mouse input. Mac has no native virtual Xbox gamepad, analog steering or partial trigger pressure through this route.

The current receiver and Android app renew a three-second connection while active. If acknowledgments stop, the app releases local actions and reconnects with all controls at rest. An older receiver can show a warning that Wi-Fi-loss cleanup is unavailable. Use the linked package for the current behavior.

### Xbox and the optional Omni2 joystick

Use a **Raspberry Pi Pico W or Pico WH with the RP2040 chip**, a micro-USB data cable and an Xbox Adaptive Controller (XAC) with a compatible rear DC supply for its side ports. A new Pico must be programmed before use.

1. Follow the [phone Pico firmware guide](https://github.com/kortorder/simplecontroller-pico-wifi-bridge) to build the board for your 2.4 GHz Wi-Fi and the XAC’s **left** USB port. Keep your Wi-Fi settings and configured firmware private.
2. Connect the phone Pico in the **left** port. Open **Bridge menu → Connection settings → Pico W / Xbox bridge (SCX2)** and enter port **42736**. Choose how to find that board.
   - **Automatic.** For phone firmware built with `--app-discovery`, turn on **Find my Pico automatically**. Enter the **phone** board’s Wi-Fi MAC address from your router in **Phone Pico Wi-Fi ID**. Use the 12 hexadecimal characters, optionally separated into pairs by colons or hyphens. No IP address or Wi-Fi password is needed in the app.
   - **Manual.** Turn automatic lookup off. Enter the phone Pico’s current IPv4 address from your router or the bridge guide’s discovery helper. Update that address if it changes.
3. For ordinary triggers select **LT and RT output → USB buttons (full press)**. In Xbox Accessories assign **X1 → Left Trigger** and **X2 → Right Trigger** in an editable XAC profile. Save it and select its slot on the controller. Other switches assigned to X1 or X2 follow those mappings too.
4. Tap **Connect**. Test A, stick movement, both triggers, release and **Release all** in Xbox Accessories. Use the game’s actual bindings for your profile.
5. For a Permobil Omni2, add a [second Pico W with the chair firmware](https://github.com/kortorder/omni2-pico-xbox-joystick) in the **right** port. With the chair parked, select **Bluetooth → Mouse 2**. The chair project’s Mac editor lets you set unwanted nudge buttons to **Off**.

**Share the right stick.** Both boards need the optional [shared-stick firmware](https://github.com/kortorder/simplecontroller-pico-wifi-bridge/blob/main/docs/CHAIR_RIGHT_STICK_RELAY.md) for phone aim and the chair joystick to work through the right port. Phone right-stick movement takes priority. Center the phone stick to hand control back to the chair. This works at the firmware level. Android still connects only to the phone Pico.

**If an address changes.** Automatic lookup finds the same phone Pico again on your local network. If A works but the phone cannot move the camera, check the separate link between the two Picos. Enable discovery on both relay builds using the **chair** Pico’s Wi-Fi identifier. Center both sticks before testing again. See [connection behavior](BRIDGE_CONNECTION_BEHAVIOR.md).

**Other hardware.** The ordinary XAC setup cannot plug straight into Sony Access or PS5. Read the [PlayStation section of the FAQ](FAQ.txt) before buying hardware. The phone and chair USB controls and X1/X2 trigger mappings were tested with iPhone and Xbox. Android checks used an emulator.

## Choose the trigger output

- **Off** keeps the basic USB stick and button setup. New installations start here.
- **USB buttons (full press)** sends every positive LT or RT value as 100%. A saved `LT:0.5,RT:0.7` presses both fully. The connected display reflects full presses and releases. Practice preserves the requested 50% and 70%.
- **Adjustable (circuit)** needs the extra [analog circuit](https://github.com/kortorder/simplecontroller-pico-wifi-bridge/blob/main/docs/ANALOG_TRIGGER_HARDWARE.md) and matching firmware for proportional input at the XAC trigger jacks.
- **USB adjustable (Cronus Zen)** uses the separate [XInput firmware](https://github.com/kortorder/simplecontroller-pico-wifi-bridge/blob/main/docs/CRONUS_ZEN.md) and a Cronus Zen. A possible chair route uses the XAC independently with Xbox Controller Assist. The Zen and combined-chair setup still needs physical verification.

Changing a setting does not reflash either board. Each option requires matching hardware and firmware. The app preserves your saved values and never silently changes trigger modes. See [USB trigger setup](USB_TRIGGER_OUTPUT.md).

## Keep the connection while changing pages

Once the Pico is connected, switching pages and profiles, editing, opening connection settings or choosing **Release all** clears old actions. The app keeps the bridge enabled. Lift and touch again once the bridge confirms all phone controls are released. Temporary interruptions retry automatically.

Leaving the app stops its output. Returning in **less than five minutes** can reconnect with controls at rest. After five minutes, tap **Bridge menu → Connect bridge** again. **Disconnect** and **Practice** cancel automatic reconnection. See [connection behavior](BRIDGE_CONNECTION_BEHAVIOR.md).

## Try one-finger controls

Start with **One-finger demo** in Practice. To customize a control, tap **Edit**, then hold the control. Leave global Hold and Turbo off when trying these examples.

### Tap, hold or repeat

- **Tap to toggle** holds an ordinary button until the next tap. For example, switch on RB, lift and use another button.
- On a separate button, choose **Hold toggles** at **1000 ms** and **Tap to repeat → Triple tap**. Set **Auto-tap interval** to **100 ms**. One or two taps work normally. Three fast taps start 10 presses a second. Holding for one second locks a steady press. Tap once to stop either mode. Double tap is another repeat option.
- **Press immediately while waiting for Hold Toggle** starts a plain hold button on touch. Leave it off for the traditional hold threshold. **Center left stick before pressing** helps stop movement before picking something up.

### Aim, focus and fire

In **Button Aim Surface**, turn on **Aim while pressed**, select **Right stick** for **Aim output** and **Immediate** for timing. Type one of these actions into the payload field. Start touching to aim. Drag on the same button to move the camera.

| Action | Payload | Options |
| --- | --- | --- |
| Aim only | `LT:1.0` | Lift to release. |
| Aim and fire continuously | `LT:1.0,RT:1.0` | Keep both triggers pressed while touching. |
| Aim with rapid taps | `LT:1.0,RT:1.0(R100)(U50)` | Press RT for 50 ms every 100 ms. |
| Aim and Focus | `LT:1.0,X360LS,X360RS` | Enable **Hold to keep aiming** to click both sticks when aim locks. |
| Aim with a scope | `LT:1.0,X360RS(D200)(U200)` | Enable **Hold to keep aiming** for a delayed right-stick click after lock. |

With **Hold to keep aiming**, aim starts on touch. Hold for the chosen time to lock, then lift and use a different button. Drag the locked pad to adjust aim. On the Focus and scope pads, tap once to switch Focus while staying aimed. Double-tap without dragging to exit aim.

Leave **Hold to keep aiming** off for the rapid-fire example. For standalone Focus, name an ordinary button **Focus**, set its payload to `X360LS,X360RS` and enable **Tap to toggle**. Each tap sends a 150 ms click of both sticks. Tap Focus, lift, press Y and tap Focus again to send the exit click. The game can end Focus independently.

Use **All controls → Aim start boost** to adjust small drags from 0% to 20% per profile. It affects direct LT right-stick aim buttons and right-stick aiming rings. Increase gradually if the game ignores tiny movements. Lower it if the camera jumps.

### Steer, accelerate and brake

Create a new button and tap **Use Drive + Brake** under **Button Aim Surface**. This replaces that button’s action. Touch for full acceleration and drag sideways to steer. Move vertically to brake and steer in reverse. Slide sideways to accelerate again. Lift to release. Set **Double-tap for nitro** to your game’s button. Tap twice in one spot and keep steering on the second touch.

For a separate vertical steering pad, set **Aim output → Left stick** and **Stick movement → Up/down for steering**. Up steers left and down steers right. Choose **Reverse left/right** to swap the direction. Use `RT:1.0` for gas, `LT:1.0` for brake or an empty payload for steering alone.

### Move and press a button together

- **Stick+ mode** adds buttons while you move. Try a forward Regular Boost at 50% with `X360LS` and a Super Boost at 95% with `X360A(U100)`. This gives ordinary movement, a sprint click and then a jump tap if your game uses those bindings. Choose **Use extended Boost thresholds** to set different distances by direction.
- **Deliberate edge reactivation** lets you set how far to move back before triggering another edge tap. **Repeat Stick+ digital buttons** can repeat a button while you stay in its stage.
- Choose **Edit → Add → Auto-center toggle** to change how sticks behave while playing. Tap it to switch between returning to center and staying where you lift. **Center** stops retained stick movement. The toggle leaves your saved stick settings intact. A Stick+ direction can also use `AUTO_CENTER_TOGGLE` on its own.

### Touch Aim, floating rings and macros

**Touch Aim** uses measurements from your touchscreen. Tune sensitivity and entry confirmation by stage. Try a floating ring or separate aim and fire pads if comfortable touches give similar readings. Rings support movement, fine aiming and extra actions at different distances. **Finish** can require a direct tap. See [timing and stages](PAYLOAD_MODIFIERS_AND_STAGE_TUNING.md) and [floating rings](FLOATING_RING_OPTIONS_PLAIN_ENGLISH.txt).

**Macro Mode** completes a sequence after one tap. A command defaults to 200 ms. Try `X360A(U100),X360A(D500)(U100),X360B(D800)(U100)`. It taps A immediately, A again at 500 ms and B at 800 ms. **D** counts from the initial touch. **U** sets each press length. Commands with the same delay start together. Extra taps during a run are ignored. **Stop**, interruptions, editing and changing page or profile cancel the sequence. See the [macro guide](MACRO_MODE_AND_PAYLOAD_PORTING.md).

The [instructional videos](videos/README.md) show the iPhone interface. Use Android’s own picture guide and these written steps for menu locations.

## Build from source

Open the extracted project in Android Studio or use JDK 21, Android SDK Platform 36 and Build Tools 35.0.0. Run these commands from the repository root.

```sh
bash gradlew testCommunityDebugUnitTest assembleCommunityDebug lintCommunityDebug
```

The build produces `app/build/outputs/apk/community/debug/app-community-debug.apk`. Local builds use your own debug signing key. Use the [signed APK from the release](https://github.com/kortorder/simplecontroller-android/releases/tag/v0.25.0-preview11) to update an installed community preview.

The community release uses `bash gradlew assembleCommunityRelease`. It produces an unsigned, non-debuggable APK for signing with the existing community key. The key stays private. For instrumentation against this release, use `bash gradlew -PtestCommunityRelease assembleCommunityReleaseAndroidTest`. Sign both the app and its matching test APK with the same local test key on an isolated emulator. Keep the test APK private.

The Gradle wrapper, original Windows receiver Python sources, tests, and profile tools are included. [Dependency notices](docs/THIRD_PARTY_NOTICES.txt) · [Report a problem](https://github.com/kortorder/simplecontroller-android/issues)
