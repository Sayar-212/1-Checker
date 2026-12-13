# Test Android Project

This is a minimal Android project used to test the **1°** plugin.

It contains intentionally bad code that violates:
- Memory safety (static Context, inner Handler, GlobalScope)
- MVVM layer boundaries (ViewModel importing View, UI importing Repository)
- Clean Architecture (business logic in Activity, direct instantiation)
- Best practices (force unwrap, hardcoded strings, raw Log calls)
- Coroutine rules (GlobalScope, Dispatchers.Main in ViewModel)

## How to use

1. Open the plugin project in IntelliJ IDEA
2. Run `.\gradlew.bat runIde` — a sandbox Android Studio opens
3. In the sandbox: `File → Open → test-android-project/`
4. Stage the files:
   ```
   git init
   git add app/src/main/java/com/example/testapp/ui/UserDashboardActivity.kt
   git add app/src/main/java/com/example/testapp/viewmodel/UserDashboardViewModel.kt
   ```
5. Click the **1°** tab at the bottom → **▶ Run Analysis**
