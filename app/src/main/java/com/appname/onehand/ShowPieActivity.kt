package com.appname.onehand

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.appname.onehand.core.data.ServiceStatus

/**
 * Target of the home-screen shortcut. It has no UI: it asks the accessibility service to open the
 * pie (kept open until you tap outside it) and closes itself right away.
 */
class ShowPieActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ServiceStatus.state.value.running) {
            ServiceStatus.send(ServiceStatus.Command.SHOW_PIE)
        } else {
            Toast.makeText(this, R.string.shortcut_service_off, Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
