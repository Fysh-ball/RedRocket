# Red Rocket

Red Rocket is an automated emergency response app that keeps your contacts informed when it matters most.

When an emergency alert hits your device, Red Rocket detects it, matches it against your custom scenarios, and automatically sends your pre-written message to the people you chose. No fumbling with your phone. No hoping you remember who to call.

<p>
<img src="docs/screenshots/1-make-your-plan.png" width="30%" alt="The first page of setup: four short questions make the plan">
<img src="docs/screenshots/2-check-your-plan.png" width="30%" alt="A tornado plan to check: the alert words, the number to text and the message">
<img src="docs/screenshots/3-you-are-set.png" width="30%" alt="Setup finished: what the phone will send, and to whom">
</p>

---

## Download

Latest release: **[github.com/Fysh-ball/RedRocket/releases/latest](https://github.com/Fysh-ball/RedRocket/releases/latest)**

Download the APK and open it. Android will ask you to allow installs from this
source the first time.

To have it update itself, add this repository to
[Obtainium](https://github.com/ImranR98/Obtainium) once. See
[Keeping Red Rocket updated](#keeping-red-rocket-updated).

---

## What it does

**Automated alert detection**
Red Rocket listens for emergency broadcasts through Android's cell broadcast system and notification listener. When an alert comes in, it checks the content against your keywords and decides whether to send.

**Works worldwide**
Alert filters come with presets covering 14 disaster categories and detection keywords in 22 languages across 35 countries. The app auto-detects your region and dial code. If you travel or your SIM doesn't match, you can set it manually.

**Scenarios and groups**
You set up scenarios in advance. Each scenario has keywords that trigger it, and one or more groups of contacts with their own message. A "family" group might get one message, a "coworkers" group gets another. When the scenario fires, all groups send at once.

**Alert filters**
Each scenario can have Activation Keywords (words that must match for it to fire) and Block Phrases (words that cancel a trigger even if the keywords match, like "this is a test"). Tap a preset to add a whole category at once. Tap it again to remove it.

**Adaptive delivery**
Messages go out in parallel by default. If the network is struggling and sends start failing, it drops to sequential mode and eventually enters Lazarus retry mode, which keeps retrying failed messages. Messages are retried for up to 4 hours, and unsent ones resume after a reboot or crash.

**Two-way responses**
After sending, Red Rocket listens for replies. Contacts reply with 1 (safe), 2 (safe but wants updates), or 3 (emergency). The dashboard tracks who responded, what they said, and who still hasn't replied.

**False alarm protection**
The detection engine runs 8 steps before firing, including hard blocks for test alerts, multilingual phrase matching, and a trust-level check based on which app the alert came from. It does not fire on test messages. AMBER alerts pass through like any other alert — add "amber alert" as an activation keyword if you want your scenario to trigger on them.

**Force send**
Need to send without waiting for an alert? There's a manual send option with a captcha and countdown so you don't fire it by accident.

**Home screen widget**
A widget shows Red Rocket's current status without opening the app.

**Backup and restore**
Export your scenarios to a file. Restore them on a new device in seconds.

---

## Privacy

No accounts. No servers. Your contacts, scenarios, and messages never leave your device.

In a default install the only outbound request is a read-only version check to GitHub on launch, to notify you when an update is available. No personal data is sent.

One optional feature adds a second request, and it exists because Red Rocket has a companion. [Event Horizon Web](https://event-horizon.fysh.site) is a separate app that maps what is happening and where; the two are independent and each works alone, but they cover different halves of the same moment. Red Rocket tells your people. Event Horizon tells you what you are looking at.

Alert enrichment is what connects them, and it is **off by default**; if you switch it on, then when an alert fires the app sends your approximate coordinates to the Event Horizon Web API to ask what is happening within 15 km, so the alert can be shown with context. Leave it off and no location ever leaves the phone. Full detail in [legal/PERMISSIONS_JUSTIFICATION.md](legal/PERMISSIONS_JUSTIFICATION.md).

No data collection. No telemetry. No analytics. Full stop.

---

## Setup

On first launch, you'll be walked through the permissions the app needs. The two most important are notification access (to read alerts from the system) and battery optimization exemption (so Android does not kill the app in the background).

After setup, create a scenario, add contacts, write a message, and optionally set keywords or pick from the regional presets. The app handles the rest.

There's a test send option in Settings if you want to verify everything is working before you need it.

---

## Keeping Red Rocket updated

Red Rocket does not send update notifications, by design. The only notification you will ever see from Red Rocket is an active emergency alert, a response from a contact, or the foreground status while it is sending. Everything else, including "a new version is available", is handled quietly inside the app when you next open it.

This is intentional. If Red Rocket pinged you for updates, you would eventually learn to swipe its notifications away without reading them, and the first time a real emergency fired, you might miss it. The app's notification channel has one job.

If you want Red Rocket to update itself automatically the way a Play Store app would, install [**Obtainium**](https://github.com/ImranR98/Obtainium). It is a free, open-source app that watches a list of GitHub repositories for you and installs new APKs in the background. Add this repository to Obtainium once, and you are done. Obtainium handles the version check, the download, and the install. Red Rocket never has to run in the background or ask for extra permissions.

Alternatively, when you open Red Rocket, it checks GitHub once and shows a small banner at the top of the main screen if a newer version is available. Tap it to go to the release page.

---

## A note

This app was designed and quality tested by me. While I wish I could have written it myself, current world events makes me believe that this app needed to exist ASAP. While most of the issues have been ironed out, I am only human. I probably did make mistakes so please if there are any issues report it and I'll fix it right away. I use this app too lol.

Red Rocket was built with AI assistance, under a written engineering spec
that lives in this repo. How that actually works, what constrains it, and
where the process is weak: [How Red Rocket was built](HOW_THIS_WAS_BUILT.md).

If you did find this app useful please consider donating me a cup of rice!

[![ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/fysh_yum)

---

## Privacy and permissions

Red Rocket has no accounts, no analytics and no backend of its own. What it
collects, what it never leaves the device with, and why it asks for each
permission are written out in full:

- [Privacy policy](legal/PRIVACY_POLICY.md)
- [Permissions justification](legal/PERMISSIONS_JUSTIFICATION.md)
- [Play Store data safety answers](legal/DATA_SAFETY_RESPONSES.md)
- [How Red Rocket was built](HOW_THIS_WAS_BUILT.md)

## License

Red Rocket is licensed under the GNU Affero General Public License v3.0. See [LICENSE](LICENSE).
