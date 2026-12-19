package dk.simon.plexhome.tvguide

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dk.simon.plexhome.PlexLog

/** Opens a channel in its own app: the channel link if there is one, else the app itself. */
class LiveLauncher(private val context: Context) {

    sealed interface Result {
        data object Opened : Result
        data class Failed(val message: String) : Result
    }

    fun open(channel: TvChannel): Result {
        val target = channel.live ?: return Result.Failed("${channel.name} kan ikke ses live fra Homex.")
        val packages = listOf(target.packageName) + target.altPackages
        val pm = context.packageManager
        for (pkg in packages) {
            target.uri?.let { uri ->
                val link = Intent(Intent.ACTION_VIEW, uri.toUri()).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (link.resolveActivity(pm) != null && start(link)) {
                    PlexLog.i("Live: ${channel.name} via $pkg link $uri")
                    return Result.Opened
                }
            }
            val launch = (pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg))
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launch != null && start(launch)) {
                PlexLog.i("Live: ${channel.name} – opened $pkg (no channel link)")
                return Result.Opened
            }
        }
        return Result.Failed("${target.appName} er ikke installeret.")
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}
