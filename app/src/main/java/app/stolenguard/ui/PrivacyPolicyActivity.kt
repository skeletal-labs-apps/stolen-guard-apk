package app.stolenguard.ui

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import app.stolenguard.BuildConfig
import app.stolenguard.R

class PrivacyPolicyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_privacy_policy)
        findViewById<TextView>(R.id.privacy_effective_text).text = if (BuildConfig.INTERNAL_TEST_BUILD) {
            "Effective 2 December 2026 · Internal Test Only"
        } else {
            "Effective 2 December 2026"
        }
        if (!BuildConfig.INTERNAL_TEST_BUILD) {
            findViewById<TextView>(R.id.privacy_body_text).apply {
                text = text.toString()
                    .replace(
                        "Technical records are kept only while reasonably needed to operate, secure and improve Stolen Guard or meet legal duties. Support submissions may be retained while a request is investigated. A future public release must publish specific retention periods and a verified deletion-request channel before production distribution.",
                        "Optional analytics retention is managed through the configured Firebase project. Crash and non-fatal diagnostics are removed when no longer needed for reliability or security work. Support submissions may be retained for up to 24 months after the last response unless a longer period is required for security, fraud prevention or law. Use More › Support to request deletion of a support submission or optional installation-linked diagnostic data.",
                    )
                    .replace(
                        "Use More › Support inside Stolen Guard to contact Skeletal Labs Limited about privacy or technical issues. This internal-test policy must receive legal review and a public privacy contact before production release.",
                        "Use More › Support inside Stolen Guard to contact Skeletal Labs Limited about privacy, deletion requests or technical issues. A public copy of this policy is provided on the official Stolen Guard download site.",
                    )
            }
        }
        findViewById<Button>(R.id.privacy_back_button).apply {
            enableTactilePress()
            setOnClickListener { finish() }
        }
    }
}
