package com.codr.app

import android.app.Application
import com.codr.app.ui.AppState

class CodrApplication : Application() {
    /** Lives as long as the process, so navigation and running code survive rotation. */
    val state: AppState by lazy { AppState(this) }
}
