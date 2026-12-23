package com.greenlight.usbcam

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LeakGuardTest {
    private val sources: Map<String, String> = File("src/main/java").walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .associate { it.name to it.readText() }

    private fun pairs(open: Regex, close: Regex): List<String> =
        sources.filter { (_, text) -> open.containsMatchIn(text) && !close.containsMatchIn(text) }.keys.sorted()

    @Test fun sourcesAreFound() {
        assertTrue("no Kotlin sources found under src/main/java", sources.size > 20)
    }

    @Test fun everyReceiverIsUnregistered() {
        val bad = pairs(Regex("""registerReceiver\("""), Regex("""unregisterReceiver\("""))
        assertTrue("registerReceiver without unregisterReceiver in $bad", bad.isEmpty())
    }

    @Test fun everyExecutorIsShutDown() {
        val bad = pairs(Regex("""Executors\.new"""), Regex("""\.shutdown(Now)?\(\)"""))
        assertTrue("executor never shut down in $bad", bad.isEmpty())
    }

    @Test fun everyWakeLockIsReleasedAndBounded() {
        val bad = pairs(Regex("""newWakeLock\("""), Regex("""\.release\(\)"""))
        assertTrue("wake lock never released in $bad", bad.isEmpty())
        val unbounded = sources.filter { (_, text) -> Regex("""\.acquire\(\)""").containsMatchIn(text) }.keys
        assertTrue("wake lock acquired without a timeout in $unbounded", unbounded.isEmpty())
    }

    @Test fun foregroundServiceIsOnlyStoppedFromInside() {
        val bad = sources.filter { (_, text) -> Regex("""\bstopService\(""").containsMatchIn(text) }.keys
        assertTrue("stopService can end a foreground service before it has called startForeground: $bad", bad.isEmpty())
    }

    @Test fun everyProcessIsDestroyed() {
        val bad = pairs(Regex("""ProcessBuilder\("""), Regex("""\.destroy\(\)"""))
        assertTrue("process never destroyed in $bad", bad.isEmpty())
    }

    @Test fun everyListenerIsRemoved() {
        val bad = pairs(Regex("""Remote\.addListener\("""), Regex("""Remote\.removeListener\("""))
        assertTrue("Remote listener never removed in $bad", bad.isEmpty())
    }

    @Test fun everySensorLocationAndSocketIsLetGo() {
        val bad = pairs(Regex("""\.registerListener\("""), Regex("""\.unregisterListener\(""")) +
            pairs(Regex("""requestLocationUpdates\("""), Regex("""\.removeUpdates\(""")) +
            pairs(Regex("""ServerSocket\("""), Regex("""socket\?\.close\(\)"""))
        assertTrue("sensor, location or socket never let go in $bad", bad.isEmpty())
    }

    @Test fun positionsAndSharingAddressesStayOutOfTheLog() {
        val bad = sources.filter { (_, text) -> Regex("""Log\.\w\([^\n]*(latitude|longitude|server\.|\burl\b)""").containsMatchIn(text) }.keys
        assertTrue("position or sharing address logged in $bad", bad.isEmpty())
    }

    @Test fun everyUsbConnectionCanBeClosed() {
        val bad = pairs(Regex("""\.openDevice\("""), Regex("""\.close\(\)"""))
        assertTrue("USB device opened without close in $bad", bad.isEmpty())
    }

    @Test fun everyMediaObjectIsReleased() {
        val bad = pairs(Regex("""(MediaMuxer|MediaExtractor|MediaCodec\.create\w*)\("""), Regex("""\.release\(\)"""))
        assertTrue("media object never released in $bad", bad.isEmpty())
    }

    @Test fun cursorsAreClosed() {
        val bad = sources.filter { (_, text) -> Regex("""\.query\(""").containsMatchIn(text) && !text.contains(".use {") && !text.contains(")?.use {") }.keys
        assertTrue("query without use { } in $bad", bad.isEmpty())
    }

    @Test fun singletonsHoldOnlyTheApplicationContext() {
        val field = Regex("""\b(?:var|val)\s+(\w+)\s*:\s*(Activity|AppCompatActivity|View|TextureView|Context)\??\s*[=\n]""")
        val bad = mutableListOf<String>()
        for ((name, text) in sources) {
            val singleton = Regex("""(?m)^(object|internal object)\s""").containsMatchIn(text)
            val body = if (singleton) text else text.substringAfter("companion object", "")
            for (m in field.findAll(body)) {
                val v = m.groupValues[1]
                val assigns = Regex("""\b$v\s*=\s*([^\n]+)""").findAll(body).map { it.groupValues[1].trim() }.toList()
                val safe = m.groupValues[2] == "Context" && assigns.all { it == "null" || it.endsWith("applicationContext") }
                if (!safe) bad += "$name:$v"
            }
        }
        assertTrue("static Activity/View/Context field in $bad", bad.isEmpty())
    }

    @Test fun logsCarryNoSerialNumbersOrAccounts() {
        val bad = sources.filter { (_, text) -> Regex("""\bserialNumber\b|\bBuild\.getSerial\b|AccountManager|getLine1Number""").containsMatchIn(text) }.keys
        assertTrue("possible personal identifier in $bad", bad.isEmpty())
    }

    @Test fun cameraThreadTasksAreOnlyQueuedThroughTheGuardedHelper() {
        val remote = sources.getValue("Remote.kt")
        val direct = Regex("""\.execute\s*[({]""").findAll(remote).count()
        assertTrue("Remote.kt queues camera work outside post(): a closed camera thread would crash the app", direct == 1)
        assertTrue(remote.contains("catch (e: RejectedExecutionException)"))
    }

    @Test fun usbLinkIsNeverClosedFromAnotherThread() {
        val remote = sources.getValue("Remote.kt")
        val detached = remote.substringAfter("fun detached(").substringBefore("\n    fun ")
        assertTrue("detached() must mark the link gone and leave the close to the camera thread", detached.contains("abandon()") && !detached.contains(".close()"))
    }

    @Test fun cameraScreensSurviveKeyboardsDocksAndRotation() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        for (screen in listOf(".MainActivity", ".remote.RemoteActivity")) {
            val handled = manifest.substringAfter("android:name=\"$screen\"").substringAfter("android:configChanges=\"").substringBefore('"').split('|')
            val missing = listOf("orientation", "screenSize", "smallestScreenSize", "screenLayout", "keyboard", "keyboardHidden", "navigation", "uiMode") - handled.toSet()
            assertTrue("$screen restarts, and drops the camera, when $missing changes", missing.isEmpty())
        }
    }

    @Test fun foregroundServiceFollowsEveryBusyState() {
        val service = sources.getValue("RemoteService.kt")
        assertTrue("the service must not look at Remote.running alone", !service.contains("Remote.running"))
    }
}
