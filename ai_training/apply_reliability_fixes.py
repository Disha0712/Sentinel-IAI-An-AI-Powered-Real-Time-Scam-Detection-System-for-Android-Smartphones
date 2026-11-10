# 1. Update AndroidManifest.xml
manifest_path = 'app/src/main/AndroidManifest.xml'
with open(manifest_path, 'r', encoding='utf-8') as f:
    m = f.read()

m = m.replace('android:usesCleartextTraffic="true"', 'android:usesCleartextTraffic="false"')

# Remove ScamAccessibilityService
legacy_service = """        <service
            android:name=".service.ScamAccessibilityService"
            android:exported="true"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>"""

if legacy_service in m:
    m = m.replace(legacy_service, "")
else:
    # try CRLF version
    legacy_service_crlf = legacy_service.replace('\n', '\r\n')
    assert legacy_service_crlf in m, 'legacy_service not found'
    m = m.replace(legacy_service_crlf, "")

with open(manifest_path, 'w', encoding='utf-8') as f:
    f.write(m)
print("Updated AndroidManifest.xml")

# 2. Update SentinelAccessibilityService.kt: remove auth check blocking local scan
service_path = 'app/src/main/java/com/example/minorproject/service/SentinelAccessibilityService.kt'
with open(service_path, 'r', encoding='utf-8') as f:
    s = f.read()

old_auth = """        // Check Firebase login — Addendum E gate (kept, not removed)
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Log.d(TAG, "⚠ No Firebase user logged in, skipping scan")
            // Surface auth status in notification if flag is ON
            if (NeuroHawkFlags.SHOW_AUTH_STATUS_IN_UI) {
                updateForegroundNotificationStatus("Scanning paused — sign in to activate protection")
            }
            return
        }"""

new_auth = """        // Local on-device scan operates without requiring Firebase authentication
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Log.d(TAG, "ℹ Local on-device scan running for guest user (cloud features remain gated)")
        }"""

if old_auth in s:
    s = s.replace(old_auth, new_auth)
else:
    old_auth_crlf = old_auth.replace('\n', '\r\n')
    new_auth_crlf = new_auth.replace('\n', '\r\n')
    assert old_auth_crlf in s, 'old_auth not found'
    s = s.replace(old_auth_crlf, new_auth_crlf)

with open(service_path, 'w', encoding='utf-8') as f:
    f.write(s)
print("Updated SentinelAccessibilityService.kt")

