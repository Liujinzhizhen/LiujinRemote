# Shizuku API jars

Used by `PermissionPanel` for the Shizuku / Shevery permission request flow.
The four jars are extracted `classes.jar` files from the official Maven
artifacts (MIT License, RikkaApps/Shizuku-API, version 13.1.5):

- `shizuku-api-13.1.5.jar` — `rikka.shizuku.Shizuku` client API
- `shizuku-provider-13.1.5.jar` — `rikka.shizuku.ShizukuProvider`
- `shizuku-aidl-13.1.5.jar` — `moe.shizuku.server.*` AIDL stubs
- `shizuku-shared-13.1.5.jar` — shared constants

Source: `https://repo1.maven.org/maven2/dev/rikka/shizuku/`
License: `https://github.com/RikkaApps/Shizuku-API/blob/master/LICENSE` (MIT)

`AndroidManifest.xml` declares the API_V23 permission and `ShizukuProvider`
with authority `com.liujin.remote.shizuku`. At runtime Shevery exposes the
compatible `moe.shizuku.privileged.api.shizuku` provider authority and
answers `Shizuku.requestPermission()` with its native permission dialog.
