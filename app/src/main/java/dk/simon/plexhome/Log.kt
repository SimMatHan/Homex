package dk.simon.plexhome

import android.util.Log

/** Single shared log tag so everything can be filtered with `adb logcat -s PlexHome`. */
const val LOG_TAG = "PlexHome"

object PlexLog {
    fun d(message: String) = Log.d(LOG_TAG, message)
    fun i(message: String) = Log.i(LOG_TAG, message)
    fun w(message: String, throwable: Throwable? = null) = Log.w(LOG_TAG, message, throwable)
    fun e(message: String, throwable: Throwable? = null) = Log.e(LOG_TAG, message, throwable)
}
