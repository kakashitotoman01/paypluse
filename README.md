# PayPulse
Unified payment-notification dashboard for Android. Reads payment alerts (Google Pay, PhonePe, Paytm, Amazon Pay, bank apps, bank SMS notifications, Gmail notifications) via NotificationListenerService, de-duplicates them, stores them locally, and shows one consolidated "PayPulse – Today" notification plus an in-app dashboard.

## Build the APK (no Android Studio needed)
1. Create a GitHub repo and upload ALL files in this folder (keep the `.github` folder).
2. Open the repo's **Actions** tab -> **Build APK** -> wait for the green tick.
3. Open the run -> **Artifacts** -> download `PayPulse-debug-apk`, unzip, install `app-debug.apk`.

## First run
Open PayPulse -> **Enable notification access** -> turn PayPulse on.
Android 13+ sideloaded apps: if the toggle is greyed out, open Settings -> Apps -> PayPulse -> ⋮ (top right) -> **Allow restricted settings**, then try again.

## Privacy
Everything stays on the phone. No internet permission. Merchant names and reference IDs are AES-GCM encrypted with an Android Keystore key. Never asks for PINs/OTPs/passwords and never initiates payments. "Delete all history" wipes the database.
