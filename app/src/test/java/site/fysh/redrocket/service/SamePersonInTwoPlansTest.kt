package site.fysh.redrocket.service

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import android.os.Process
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import site.fysh.redrocket.EmergencyApp
import site.fysh.redrocket.model.AppDatabase
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.Scenario

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS")
class SamePersonInTwoPlansTest {

    private lateinit var app: EmergencyApp
    private val bothTexts = listOf("Go to high ground", "Go to the cellar")

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication() as EmergencyApp
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
    }

    @After
    fun tearDown() {
        app.database.close()
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `cell broadcast sends the message of each plan`() {
        savePlans()
        val action = "android.provider.Telephony.SMS_EMERGENCY_CB_RECEIVED"
        app.registerReceiver(EmergencyBroadcastReceiver(), IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        app.sendBroadcast(Intent(action).putExtra("message", "Tornado warning and flood warning. Take shelter now."))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(bothTexts, queuedTexts(2))
    }

    @Test
    fun `alert notification sends the message of each plan`() {
        savePlans()
        val listener = Robolectric.buildService(EmergencyNotificationListener::class.java).create().get()
        listener.onListenerConnected()
        val notification = Notification().apply { extras.putCharSequence(Notification.EXTRA_TEXT, "Flood warning and tornado warning. Take shelter now.") }
        listener.onNotificationPosted(StatusBarNotification(
            "com.android.cellbroadcastreceiver", "com.android.cellbroadcastreceiver",
            1, null, 0, 0, 0, notification, Process.myUserHandle(), 0L
        ))

        assertEquals(bothTexts, queuedTexts(2).map { it.substringBefore("\n") })
    }

    @Test
    fun `send by hand sends the message of each plan`() {
        sendByHand(savePlans())
        assertEquals(bothTexts, queuedTexts(2))
    }

    @Test
    fun `the same message in two plans goes out once`() {
        sendByHand(savePlans(floodMessage = "Go to the cellar"))
        assertEquals(listOf("Go to the cellar"), queuedTexts(1))
    }

    private fun savePlans(floodMessage: String = "Go to high ground"): List<Scenario> {
        fun plan(name: String, number: String, message: String) = Scenario(
            id = name, name = name, description = name.lowercase(),
            groups = listOf(Group(name = "Default", recipients = listOf(Recipient("Mom", number)), message = message))
        )
        val plans = listOf(
            plan("Tornado", "+1 555 010 0003", "Go to the cellar"),
            plan("Flood", "555-010-0003", floodMessage)
        )
        runBlocking { app.database.scenarioDao().insertScenarios(plans) }
        return plans
    }

    private fun sendByHand(plans: List<Scenario>) = runBlocking {
        val done = CompletableDeferred<Unit>()
        ManualSendGuard(app.queueManager, app.database.scenarioDao())
            .secureSendAll(CoroutineScope(Dispatchers.Default), plans) { if (it == 0) done.complete(Unit) }
        withTimeout(20_000L) { done.await() }
    }

    private fun queuedTexts(expected: Int): List<String> = runBlocking {
        val dao = app.database.pendingMessageDao()
        withTimeoutOrNull(10_000L) { while (dao.getPending().size < expected) delay(50) }
        dao.getPending().map { it.message }.sorted()
    }
}
