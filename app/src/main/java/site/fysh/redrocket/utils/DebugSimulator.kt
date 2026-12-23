package site.fysh.redrocket.utils

import android.content.Context
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.queue.MessageQueueManager
import site.fysh.redrocket.service.EmergencySendingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

/**
 * Orchestrates simulation runs.
 * AGENTS.md: Debug tools separate from production logic.
 */
class DebugSimulator(
    private val context: Context,
    private val queueManager: MessageQueueManager,
    private val mockSender: MockSmsSender
) {
    private val simulatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Stops a running test. The scope itself stays usable: this object outlives the ViewModel. */
    fun cancel() { simulatorScope.coroutineContext.cancelChildren() }

    fun runLoadTest(recipientCount: Int, failureRate: Double) {
        mockSender.failureRate = failureRate
        val dummyRecipients = (1..recipientCount).map { i ->
            Recipient("Test User $i", "555${1000 + i}")
        }
        simulatorScope.launch {
            queueManager.clearQueue()
            queueManager.clearStats()
            // Reset adaptive controller and rate limiter so prior session state
            // (SEQUENTIAL/LAZARUS mode, last-send timestamp) does not contaminate
            // load test throughput numbers.
            val app = context.applicationContext as EmergencyApp
            app.adaptiveController.reset()
            app.rateLimiter.reset()
            queueManager.enqueueScenario(dummyRecipients, "MOCK DEBUG MESSAGE", MessageQueueManager.LOAD_TEST_ID)

            // Start the foreground service to process the queue and show notifications
            EmergencySendingService.startService(context)
        }
    }
}
