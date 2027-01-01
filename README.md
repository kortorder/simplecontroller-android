# Simple Controller for Android

Create a controller that fits your reach. Try moving with one finger, steering while accelerating or aiming while firing. In **Practice**, you can try the buttons, sticks and touchpads without connecting a game.

**Android community preview 0.24.1-preview10 (build 32)** · Android 7 or newer. This guide covers the latest Pico connection options. The signed APK is unchanged.

[Download the Android APK](https://github.com/kortorder/simplecontroller-android/releases/download/v0.24.1-preview10/SimpleController-Android-0.24.1-preview10.apk) · [Release and checksums](https://github.com/kortorder/simplecontroller-android/releases/tag/v0.24.1-preview10) · [Setup FAQ](FAQ.txt) · [Beginner video • 3:30](https://github.com/kortorder/simplecontroller-android/raw/refs/heads/main/videos/Simple-Controller-Beginner-Guide.mp4) · [iPhone app](https://github.com/kortorder/simplecontroller-ios)

## Get started

1. Download **SimpleController-Android-0.24.1-preview10.apk** on your Android phone. Open the download and follow Android’s installer prompts. If asked, allow the app you used to open the APK to install it. You can switch that permission off afterward.
2. To update an earlier signed community preview, install over it to keep your saved data. The original Android app has a different identity and its own profiles. The two apps can be installed side by side.
3. New installations open an eight-page picture guide. Use **Support** in **Bridge menu** or **All controls** to replay it, find the receiver and see setup steps. Existing installations keep their profiles.
4. Open **All controls → Profiles → Game starters**. Choose Shooter, Racing, Sports or Open World. Each selection makes an editable copy. **Use standard controller** gives you the original layout. Each starter has a **Menus** page with D-pad and menu controls. Try the buttons in Practice, then edit the layout to suit your reach.

For a lower-left layout, download the [GTA 6 Prep sample](profiles/GTA-6-Prep.simplecontroller-profile.json). Use **Import controller profile** on Android and keep your existing profiles. The sample includes lower-left sticks, repeat at full forward and a direct aim-and-fire pad. Game assignments are provisional. See the [sample notes](profiles/GTA-6-Prep-Android.txt).

## Choose a connection

Open **Bridge menu → Connection settings**, select a destination and tap **Connect** after entering the address and port. Put the phone and receiver on the same trusted home network. A computer can use Ethernet. Avoid an isolated guest network.

| Destination | Setting on Android | Address and port |
| --- | --- | --- |
| Windows | **Windows / Mac receiver** | Computer IPv4 address and **42734** |
| Mac | **Windows / Mac receiver** | Computer IPv4 address and **42734** |
| Xbox Adaptive Controller | **Pico W / Xbox bridge (SCX2)** | Phone Pico IPv4 address and **42736** |
| Xbox with an Omni2 chair joystick | Same **SCX2** setting | Same phone Pico address and **42736** |

### Windows or Mac

[Download PC-Receiver.zip](https://github.com/kortorder/simplecontroller-android/releases/download/v0.24.1-preview10/PC-Receiver.zip) on the computer, extract it, and follow the [receiver setup guide](receiver/README.md). Both setups use free software and Python 3.10 or later. Neither requires a Pico or adaptive controller. Leave the receiver window open and enter the address and port printed there.

- **Windows.** Use a 64-bit Intel/AMD computer and 64-bit Python. Install the archived ViGEmBus 1.22.0 virtual controller driver linked in the guide. Run **Setup-Windows-Receiver.bat** once, then **Start-Windows-Receiver.bat** when you play. The receiver supports gamepad, keyboard and mouse input.
- **Mac.** On macOS 13 or later run **Start-Mac-Receiver.command**. Follow the Accessibility instructions for the named launcher. The receiver maps left stick to WASD, right stick to mouse movement, LT to right-click and RT to left-click. Other buttons map to keys. Use **Configure-Mac-Receiver.command** to change them. The game must accept keyboard and mouse input. Mac has no native virtual Xbox gamepad, analog steering or partial trigger pressure through this route.

The current receiver and Android app renew a three-second connection while active. If acknowledgments stop, the app releases local actions and reconnects with all controls at rest. An older receiver can show a warning that Wi-Fi-loss cleanup is unavailable. Use the linked package for the current behavior.

### Xbox and the optional Omni2 joystick

Use a **Raspberry Pi Pico W or Pico WH with the RP2040 chip**, a micro-USB data cable and an Xbox Adaptive Controller (XAC) with a compatible rear DC supply for its side ports. A new Pico must be programmed before use.

1. Follow the [phone Pico firmware guide](https://github.com/kortorder/simplecontroller-pico-wifi-bridge) to build the board for your 2.4 GHz Wi-Fi and the XAC’s **left** USB port. Keep your Wi-Fi settings and configured firmware private.
2. Connect the phone Pico in the **left** port. Find its current IPv4 address using your router’s device list or the discovery helper in the bridge guide. Enter that IPv4 address and **42736** in Android’s **Pico W / Xbox bridge (SCX2)** settings.
3. For ordinary triggers select **LT and RT output → USB buttons (full press)**. In Xbox Accessories assign **X1 → Left Trigger** and **X2 → Right Trigger** in an editable XAC profile. Save it and select its slot on the controller. Other switches assigned to X1 or X2 follow those mappings too.
4. Tap **Connect**. Test A, stick movement, both triggers, release and **Release all** in Xbox Accessories. Use the game’s actual bindings for your profile.
5. For a Permobil Omni2, add a [second Pico W with the chair firmware](https://github.com/kortorder/omni2-pico-xbox-joystick) in the **right** port. With the chair parked, select **Bluetooth → Mouse 2**. The chair project’s Mac editor lets you set unwanted nudge buttons to **Off**.

**Share the right stick.** Both boards need the optional [shared-stick firmware](https://github.com/kortorder/simplecontroller-pico-wifi-bridge/blob/main/docs/CHAIR_RIGHT_STICK_RELAY.md) for phone aim and the chair joystick to work through the right port. Phone right-stick movement takes priority. Center the phone stick to hand control back to the chair. This works at the firmware level. Android still connects only to the phone Pico.

**If an address changes.** Android preview 10 uses the phone Pico’s current IPv4 address. Update it in Connection settings or reserve that address in your router. The iPhone’s automatic Bonjour lookup is separate. To let the two boards find each other after the **chair** address changes, enable discovery on both relay builds using the chair Pico’s Wi-Fi identifier. If A works while the phone camera does nothing, check this second connection and let both sticks return to center before trying again.

**Other hardware.** The ordinary XAC setup cannot plug straight into Sony Access or PS5. Read the [PlayStation section of the FAQ](FAQ.txt) before buying hardware. The phone and chair USB controls and X1/X2 trigger mappings were tested with iPhone and Xbox. Android acceptance checks used an emulator. Physical Android gameplay still needs testing.

## Choose the trigger output

- **Off** keeps the basic USB stick and button setup. New installations start here.
- **USB buttons (full press)** sends every positive LT or RT value as 100%. A saved `LT:0.5,RT:0.7` presses both fully. The connected display reflects full presses and releases. Practice preserves the requested 50% and 70%.
- **Adjustable (circuit)** needs the extra [analog circuit](https://github.com/kortorder/simplecontroller-pico-wifi-bridge/blob/main/docs/ANALOG_TRIGGER_HARDWARE.md) and matching firmware for proportional input at the XAC trigger jacks.
- **USB adjustable (Cronus Zen)** uses the separate [XInput firmware](https://github.com/kortorder/simplecontroller-pico-wifi-bridge/blob/main/docs/CRONUS_ZEN.md) and a Cronus Zen. A possible chair route uses the XAC independently with Xbox Controller Assist. The Zen and combined-chair setup still needs physical verification.

Changing a setting does not reflash either board. Each option requires matching hardware and firmware. The app preserves your saved values and never silently changes trigger modes. See [USB trigger setup](USB_TRIGGER_OUTPUT.md).

## Keep the connection while changing pages

Once the Pico is connected, switching pages and profiles, editing, opening connection settings or choosing **Release all** clears old actions. The app keeps the bridge enabled. Lift and touch again once the bridge confirms all phone controls are released. Temporary interruptions retry automatically.

Leaving the app stops its output. Returning in **less than five minutes** can reconnect with controls at rest. After five minutes, tap **Connect** again. **Disconnect** and **Practice** cancel automatic reconnection. See [connection behavior](BRIDGE_CONNECTION_BEHAVIOR.md).

## Use more than one action with a finger

- **Bridge menu**, **Camera Follow** and **All controls** are on the play screen. **All controls** includes camera strength, profiles and pages. Camera Follow is available for computer use. The Pico route sends gamepad inputs.
- **Button Aim** lets you hold a button action and control aim by dragging. For example, `LT:0.5,RT:0.7(D100)(R200)` holds LT immediately while RT starts after 100 ms and repeats every 200 ms.
- **TouchAim** supports sensitivity and entry confirmation for each manual stage. A delayed release can continue after the contact shrinks past a threshold. Floating rings allow separate movement and aim bands, direct fine aiming and a Finish button that ignores swipes. See [timing and stages](PAYLOAD_MODIFIERS_AND_STAGE_TUNING.md) and [floating rings](FLOATING_RING_OPTIONS_PLAIN_ENGLISH.txt).
- **Macro Mode** finishes a timed sequence after you lift. Tap **Edit**, hold a button and enable **Macro Mode** under **Behavior**. A command defaults to 200 ms. `X360A(U100),X360A(D500)(U100),X360B(D800)(U100)` taps A, taps A again at 500 ms, then taps B at 800 ms. **D** counts from the initial touch. **U** controls each press length. Extra taps during a run are ignored. **Release all**, interruptions, editing and changing page or profile cancel it. See the [macro guide](MACRO_MODE_AND_PAYLOAD_PORTING.md).

The [instructional videos](videos/README.md) demonstrate the iPhone interface. Android includes its own picture guide. The iPhone’s movable menus, live auto-center toggle, Drive + Brake pad, repeat tap selector and aim start boost are specific to that version. Back up profiles with the app you used to make them.

## Build from source

Open the extracted project in Android Studio or use JDK 21, Android SDK Platform 36 and Build Tools 35.0.0. Run these commands from the repository root.

```sh
bash gradlew testCommunityDebugUnitTest assembleCommunityDebug lintCommunityDebug
```

The build produces `app/build/outputs/apk/community/debug/app-community-debug.apk`. Local builds use your own debug signing key. Use the [signed APK from the release](https://github.com/kortorder/simplecontroller-android/releases/tag/v0.24.1-preview10) to update an installed community preview.

The Gradle wrapper, original Windows receiver Python sources, tests, and profile tools are included. [Dependency notices](docs/THIRD_PARTY_NOTICES.txt) · [Report a problem](https://github.com/kortorder/simplecontroller-android/issues)
