package app.margin.core.data.security

import android.util.Log

internal fun interface DiagnosticLogger {
    fun event(name: String)
}

internal object AndroidDiagnosticLogger : DiagnosticLogger {
    override fun event(name: String) {
        Log.i(TAG, name)
    }

    private const val TAG = "margin/storage"
}
