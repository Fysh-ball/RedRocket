package site.fysh.redrocket.ui.look3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import site.fysh.redrocket.model.AUTO_UNLOCK_MS
import site.fysh.redrocket.model.Group
import site.fysh.redrocket.model.LogEntry
import site.fysh.redrocket.model.PastAlert
import site.fysh.redrocket.model.Recipient
import site.fysh.redrocket.model.ResponseRecord
import site.fysh.redrocket.model.Scenario

class SentTalkTest {

    private val minute = 60_000L
    private val hour = 60 * minute
    private val t0 = 1_000 * hour

    private val grandpa = Recipient("Grandpa", "555-010-0001")
    private val sister = Recipient("Sister", "555-010-0002")
    private val mom = Recipient("Mom", "555-010-0003")
    private val dad = Recipient("Dad", "555-010-0004")
    private val neighbor = Recipient("Neighbor", "555-010-0005")

    private fun plan(name: String, vararg people: Recipient, message: String = "$name message") =
        Scenario(id = "id-$name", name = name, groups = listOf(Group(name = "Default", recipients = people.toList(), message = message)))

    private val tornado = plan("Tornado", neighbor, dad, mom, sister, grandpa)
    private val flood = plan("Flood", mom)

    private fun alert(at: Long, plans: String, id: Long = at) =
        PastAlert(id = id, messageContent = "Alert $id", triggeredAt = at, scenariosTriggered = plans)

    private fun byAlert(at: Long) = LogEntry(timestamp = at, eventType = "scenario_triggered", description = "")
    private fun byHand(at: Long) = LogEntry(timestamp = at, eventType = "manual_send", description = "")

    private fun reply(who: Recipient, code: Int, at: Long, phone: String = who.phoneNumber, planId: String = "id-Tornado") =
        ResponseRecord(scenarioId = planId, phoneNumber = phone, recipientName = who.name, responseCode = code, responseText = "", receivedAt = at)

    private fun talk(
        plans: List<Scenario> = listOf(tornado, flood),
        alerts: List<PastAlert> = emptyList(),
        logs: List<LogEntry> = emptyList(),
        replies: List<ResponseRecord> = emptyList()
    ) = sentTalk(plans, alerts, logs, replies, replyListenHours = 1, region = "US")

    private fun SentTalk?.planNames() = this?.plans?.map { it.name }
    private fun SentTalk?.names() = this?.people?.map { it.person.name }

    @Test
    fun `the sample page - urgent, wants updates, safe newest first, then no reply yet`() {
        val result = talk(
            alerts = listOf(alert(t0, "Tornado"), alert(t0 - 48 * hour, "", id = 2)),
            logs = listOf(byAlert(t0 + 1)),
            replies = listOf(
                reply(dad, 1, t0 + 4 * minute), reply(mom, 1, t0 + 5 * minute),
                reply(sister, 2, t0 + 5 * minute), reply(grandpa, 3, t0 + 7 * minute)
            )
        )
        assertEquals(listOf("Grandpa", "Sister", "Mom", "Dad", "Neighbor"), result.names())
        assertEquals(listOf(3, 2, 1, 1, null), result?.people?.map { it.reply?.responseCode })
        assertEquals(4, result?.repliedCount)
        assertEquals(5, result?.sentCount)
        assertEquals("Alert $t0", result?.alert?.messageContent)
        assertEquals(t0, result?.sentAt)
        assertEquals(listOf(SentPlan("id-Tornado", "Tornado", listOf("Tornado message"))), result?.plans)
    }

    @Test
    fun `a newer alert that sent nothing does not take the top`() {
        val result = talk(alerts = listOf(
            alert(t0 + 3 * hour, ""), alert(t0 + 2 * hour, "[scenario load timed out]"), alert(t0, "Flood"), alert(t0 - hour, "Tornado")
        ))
        assertEquals(t0, result?.alert?.triggeredAt)
        assertEquals(listOf("Flood"), result.planNames())
    }

    @Test
    fun `a send by hand after the newest alert has no alert and counts every plan it sends`() {
        val unfinished = plan("No message", dad, message = "")
        val result = talk(
            plans = listOf(tornado, flood, unfinished),
            alerts = listOf(alert(t0, "Flood")),
            logs = listOf(byAlert(t0 + 1), byHand(t0 + hour))
        )
        assertNotNull(result)
        assertNull(result?.alert)
        assertEquals(t0 + hour, result?.sentAt)
        assertEquals(listOf("Tornado", "Flood"), result.planNames())
        assertEquals(5, result?.sentCount)
    }

    @Test
    fun `a send by hand with no alert at all`() {
        assertEquals(listOf("Tornado", "Flood"), talk(logs = listOf(byHand(t0))).planNames())
    }

    @Test
    fun `plans locked by the send itself count, plans locked before it do not`() {
        val sent = tornado.copy(isLocked = true, unlockAt = t0 - 200 + AUTO_UNLOCK_MS)
        val sentEarlier = flood.copy(isLocked = true, unlockAt = t0 - 2 * hour + AUTO_UNLOCK_MS)
        val lockedByUser = plan("Fire", mom).copy(isLocked = true, unlockAt = 0)
        val result = talk(plans = listOf(sent, sentEarlier, lockedByUser), logs = listOf(byHand(t0)))
        assertEquals(listOf("Tornado"), result.planNames())
    }

    @Test
    fun `an alert after a send by hand wins, also with the logs in any order`() {
        val result = talk(
            alerts = listOf(alert(t0 + hour, "Flood")),
            logs = listOf(byHand(t0), byAlert(t0 + hour + 1))
        )
        assertEquals(t0 + hour, result?.alert?.triggeredAt)
        assertEquals(listOf("Flood"), result.planNames())
    }

    @Test
    fun `a plan name with a comma stays whole`() {
        val both = plan("Fire, smoke", dad)
        val tight = plan("Wind,hail", mom)
        val fire = plan("Fire", neighbor)
        val result = talk(plans = listOf(fire, both, tight, flood), alerts = listOf(alert(t0, "Fire, smoke,Wind,hail,Flood")))
        assertEquals(listOf("Fire, smoke", "Wind,hail", "Flood"), result.planNames())
        assertEquals(listOf("Dad", "Mom"), result.names())
    }

    @Test
    fun `a name that only starts like a known plan is not that plan`() {
        val result = talk(alerts = listOf(alert(t0, "Flood watch")))
        assertEquals(listOf(SentPlan(null, "Flood watch", emptyList())), result?.plans)
    }

    @Test
    fun `a deleted plan keeps its name`() {
        val result = talk(alerts = listOf(alert(t0, "Old, gone,Flood,Older")))
        assertEquals(listOf("Old, gone", "Flood", "Older"), result.planNames())
        assertEquals(listOf(null, "id-Flood", null), result?.plans?.map { it.id })
        assertEquals(listOf("Mom"), result.names())
    }

    @Test
    fun `a person in two plans counts once however the number is written`() {
        val alsoMom = plan("Flood", Recipient("Mama", "+1 (555) 010-0003"))
        val result = talk(
            plans = listOf(plan("Tornado", mom, dad), alsoMom),
            alerts = listOf(alert(t0, "Tornado,Flood")),
            replies = listOf(reply(mom, 1, t0 + minute, phone = "15550100003", planId = "id-Flood"))
        )
        assertEquals(listOf("Mom", "Dad"), result.names())
        assertEquals(2, result?.sentCount)
        assertEquals(1, result?.repliedCount)
    }

    @Test
    fun `each plan shows its own message to a person in both, the same message only once`() {
        val copy = plan("Copy", Recipient("Mama", "+1 (555) 010-0003"), message = "Flood message")
        val result = talk(plans = listOf(plan("Tornado", mom), flood, copy), alerts = listOf(alert(t0, "Tornado,Flood,Copy")))
        assertEquals(listOf(listOf("Tornado message"), listOf("Flood message"), emptyList()), result?.plans?.map { it.messages })
        assertEquals(1, result?.sentCount)
    }

    @Test
    fun `a group without a message was not sent`() {
        val twoGroups = Scenario(id = "g", name = "Two", groups = listOf(
            Group(name = "A", recipients = listOf(mom), message = "Come home"),
            Group(name = "B", recipients = listOf(dad), message = " ")
        ))
        val result = talk(plans = listOf(twoGroups), alerts = listOf(alert(t0, "Two")))
        assertEquals(listOf("Mom"), result.names())
        assertEquals(listOf("Come home"), result?.plans?.single()?.messages)
    }

    @Test
    fun `someone outside the sent plans who replied still shows`() {
        val result = talk(alerts = listOf(alert(t0, "Flood")), replies = listOf(reply(grandpa, 3, t0 + minute)))
        assertEquals(listOf("Grandpa", "Mom"), result.names())
        assertEquals(listOf(false, true), result?.people?.map { it.wasSent })
        assertEquals(1, result?.sentCount)
        assertEquals(0, result?.repliedCount)
    }

    @Test
    fun `a reply from before this send is no answer to it`() {
        val result = talk(alerts = listOf(alert(t0, "Flood")), replies = listOf(reply(mom, 1, t0 - 1), reply(dad, 2, t0 - 1)))
        assertEquals(listOf("Mom"), result.names())
        assertNull(result?.people?.single()?.reply)
    }

    @Test
    fun `an urgent reply from just before this send stays on top but is not counted`() {
        val result = talk(alerts = listOf(alert(t0, "Flood")), replies = listOf(reply(grandpa, 3, t0 - 10 * minute), reply(mom, 1, t0 + minute)))
        assertEquals(listOf("Grandpa", "Mom"), result.names())
        assertEquals(listOf(true, false), result?.people?.map { it.isEarlier })
        assertEquals(1, result?.repliedCount)
    }

    @Test
    fun `an urgent reply older than the listening time is over`() {
        val result = talk(alerts = listOf(alert(t0, "Flood")), replies = listOf(reply(grandpa, 3, t0 - 2 * hour)))
        assertEquals(listOf("Mom"), result.names())
    }

    @Test
    fun `replies with nothing sent still show`() {
        val result = talk(replies = listOf(reply(dad, 1, t0), reply(grandpa, 3, t0 - 24 * hour)))
        assertEquals(listOf("Grandpa", "Dad"), result.names())
        assertNull(result?.alert)
        assertNull(result?.sentAt)
        assertEquals(emptyList<String>(), result.planNames())
    }

    @Test
    fun `nothing sent and no replies is null`() {
        assertNull(talk(alerts = listOf(alert(t0, ""), alert(t0 + 1, "[scenario load timed out]"))))
    }
}
