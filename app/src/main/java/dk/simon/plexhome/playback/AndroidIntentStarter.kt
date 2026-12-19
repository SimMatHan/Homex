package dk.simon.plexhome.playback

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Turns an [IntentSpec] into a real Intent and starts it. Needs a `<queries>` entry for the package. */
class AndroidIntentStarter(private val context: Context) : IntentStarter {

    override fun start(spec: IntentSpec): StartOutcome {
        val intent = Intent(spec.action, spec.uri.toUri()).apply {
            spec.packageName?.let(::setPackage)
            spec.categories.forEach(::addCategory)
            spec.booleanExtras.forEach { (key, value) -> putExtra(key, value) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            return StartOutcome.NotFound("Ingen app kan åbne linket (er Plex-appen installeret?)")
        }
        return try {
            context.startActivity(intent)
            StartOutcome.Started
        } catch (e: ActivityNotFoundException) {
            StartOutcome.NotFound(e.message ?: "ActivityNotFoundException")
        } catch (e: SecurityException) {
            StartOutcome.NotFound(e.message ?: "SecurityException")
        }
    }
}
