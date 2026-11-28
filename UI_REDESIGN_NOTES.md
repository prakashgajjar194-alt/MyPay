# MyPay UI Refresh (based on supplied 8-screen reference)

Updated in this package:
- Replaced the primary merchant brand teal with MyPay purple across the shared Compose theme.
- Updated the primary container/dark/light palette and brand card borders.
- The Top App Bar, bottom navigation selected state, Dashboard brand surfaces, Inventory and Ledger surfaces inherit the purple palette through shared theme constants.
- Added a 6-tile Gujarati Dashboard Quick Actions grid: Sale, Purchase, Stock, Customer/Supplier, Ledger and Reports.
- Preserved the existing transaction, permissions, Draft, offline queue, Room and Supabase logic; quick actions call existing ViewModel/navigation actions.

Reference scope:
- The supplied 8 separate screen images were treated as visual references, not inserted as static screenshots.
- Existing Sale and Purchase accent colors remain green and blue respectively to preserve visual distinction.

Validation:
- Source-level changes only. A Gradle build/test was not run in this environment because the project archive does not include `gradlew` and the environment has no installed `gradle`.
- Run `gradle :app:assembleDebug` and `gradle :app:testDebugUnitTest` (or Android Studio Gradle tasks) before release.
