# Compile fixes (v4.0.1)

## Fixed files (full rewrite / hard repair)

| File | Fix |
|------|-----|
| `MainActivity.kt` | Full rewrite: Compose HomeScreen + FeatureCard + imports |
| `FileManagerActivity.kt` | Full rewrite: no `it.path` shadowing; correct scanDir |
| `PdfMakerActivity.kt` | Full rewrite: pickPdf + R |
| `UdpSendActivity.kt` | Full rewrite: named `onProgress` |
| `ReceiveActivity.kt` | `fetchFileList` catch without undefined `fileName` |
| `SendActivity.kt` | `substringBefore("/")` + `isActive` import |
| `ToolsActivity.kt` | `Icons.Default.Folder` import |
| `values*/strings.xml` | `speed_latency` = `%1$d` / `%2$d` only |

## Build

```bash
./gradlew assembleDebug
```

versionCode 62 · versionName 4.0.1
