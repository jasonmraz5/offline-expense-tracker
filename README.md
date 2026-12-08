# Offline Expense Tracker

A modern, offline-first Android expense tracker and budget manager built with Kotlin, Jetpack Compose and Room. Designed for simple personal finance tracking in Philippine pesos (₱).

## Features
- Dashboard with balance, income, expense and savings summaries
- Create, edit and delete income and expense transactions
- Built-in and user-defined categories
- Monthly category budgets with progress indicators
- Search and filter transaction history
- Monthly spending reports and category breakdown
- Persistent local storage with Room (no account or network required)
- Export transactions as CSV to device storage
- Create and restore complete local JSON backups (transactions, budgets and custom categories)
- Custom gold PeraWise launcher icon (adaptive and legacy Android launchers)
- Light and dark themes
- Minimum Android 8.0 (API 26)

## Build
Use JDK 17 and Gradle 8.9 with the Android SDK installed. Open the project in a recent Android Studio release and sync Gradle, or build from a terminal with:

```bash
gradle assembleDebug
```

The GitHub Actions workflow runs the same debug build on pushes and pull requests.

## Privacy
All financial records are stored locally on the device. The app does not require an account and does not send financial data to a server.

## License
MIT