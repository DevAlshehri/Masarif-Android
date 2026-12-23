# Masarif (مصاريف) — Offline Saudi & GCC Bank SMS Expense Tracker

**Masarif** is a 100% offline, privacy-first native Kotlin Android application that reads English and Arabic bank SMS alerts on-device and gives you a clear picture of where your money goes — with **zero internet permission** (`android.permission.INTERNET` is intentionally absent).

## Features
- **100% Offline & Private**: Zero servers, zero trackers, zero Google Play Services / Firebase dependencies. All data stays strictly in your phone's local Room SQLite database.
- **Bilingual Saudi & GCC Bank Parser (English & العربية)**: Supports Al Rajhi Bank, SNB (AlAhli), Alinma, Riyad Bank, SAB, STC Bank, stc pay, urpay, Barq, Tiqmo, Mobily Pay, AlinmaPay, Albilad, ANB, BSF, ENBD, FAB, QNB, and more.
- **Smart Noise & Duplicate Filtering**:
  - Automatically blocks OTP / verification codes, declined swipes, bill due reminders, and third-party biller receipts.
  - Deduplicates paired own-account transfers and duplicate bank transfer alerts while preserving the richest recipient details.
  - Separates internal own-account moves (`⇄`) from real spending and external transfers.
- **User-Defined Salary & Income Sources**:
  - Mark your Salary SMS once for automatic payday recognition, or designate business/client/store income transfers.
  - **Optional Salary Cycle**: Switch freely between **Calendar Month (1–30)** and **Salary Cycle** anchored to your exact payday SMS dates.
- **Auto-Learning Merchant Categories**:
  - 1-tap **Quick-Sort** and transaction inspector remember merchant rules forever across past and future SMS.
- **Full JSON Backup & Restore + Excel CSV Export**:
  - Export and restore all learned merchant rules, manual edits, salary patterns, budgets, SMS provider choices, and settings in one `.json` file.
- **Native Arabic RTL & English UI**:
  - Built with Jetpack Compose, Material 3, Android/X-style Settings pages, and a 5-step interactive Quick Guide.

## Tech Stack
- **Language**: Kotlin 2.0
- **UI**: Jetpack Compose + Material 3 + Tajawal Bold brand typography (OFL)
- **Persistence**: Room SQLite + KSP
- **Min / Target SDK**: API 26 (Android 8.0) / API 35 (Android 15)

## Build & Test
```bash
# Run all unit tests
gradle testDebugUnitTest

# Build debug APK
gradle assembleDebug
```

## License
MIT License — see [LICENSE](LICENSE).
