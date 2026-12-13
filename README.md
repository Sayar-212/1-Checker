# 1° — Android Studio Plugin

Analyses all staged Git files for Android code quality issues before you commit.
Open the tool window, hit "Run Analysis", and see all issues listed instantly.

## What it detects

| Pattern | Severity |
|---|---|
| Static Context / View reference | 🔴 Error |
| Handler as inner class | 🔴 Error |
| Context / Activity in ViewModel | 🔴 Error |
| GlobalScope in Activity/Fragment | 🔴 Error |
| Inner AsyncTask / Thread | 🔴 Error |
| Listener registered, never unregistered | 🟡 Warning |
| Bitmap decoded, never recycled | 🟡 Warning |

## How to build & run

### Prerequisites
- JDK 17
- Internet connection (Gradle downloads the IntelliJ SDK on first build)

### Test in a sandbox Android Studio
```
./gradlew runIde
```
A fresh Android Studio instance opens with the plugin loaded.

### Build the distributable zip
```
./gradlew buildPlugin
```
Output: `build/distributions/leak-inspector-plugin-1.0.0.zip`

### Install in your real Android Studio
Settings → Plugins → ⚙ → Install Plugin from Disk → pick the zip → Restart

## Usage

1. Stage some files: `git add MyActivity.kt`
2. Open the **Leak Inspector** tab at the bottom of Android Studio
3. Click **▶ Run Analysis**
4. Issues appear in the list — double-click any item to jump to that line
