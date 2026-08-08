package nep.timeline.cirno.entity

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.Mockito
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mockStatic
import nep.timeline.cirno.utils.PKGUtils

class AppRecordTest {

    private fun appInfo(packageName: String, uid: Int): ApplicationInfo {
        val info = ApplicationInfo()
        info.packageName = packageName
        info.uid = uid
        info.flags = 0
        return info
    }

    /** AppRecord 构造依赖 PKGUtils.getUserId（Android API），JVM 测试用 mock 固定 userId */
    private fun newRecord(packageName: String, userId: Int): AppRecord {
        var record: AppRecord? = null
        mockStatic(PKGUtils::class.java).use { pkg ->
            `when`(PKGUtils.getUserId(anyInt())).thenReturn(userId)
            record = AppRecord(appInfo(packageName, 10000 + userId))
        }
        return record!!
    }

    @Test
    fun equals_samePackageAndUser() {
        val a = newRecord("com.test.app", 0)
        val b = newRecord("com.test.app", 0)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test
    fun equals_differentPackageNotEqual() {
        val a = newRecord("com.test.app", 0)
        val b = newRecord("com.test.other", 0)
        assertNotEquals(a, b)
    }

    @Test
    fun equals_differentUserNotEqual() {
        val a = newRecord("com.test.app", 0)
        val b = newRecord("com.test.app", 1)
        assertNotEquals(a, b)
    }

    @Test
    fun equals_selfAndNull() {
        val a = newRecord("com.test.app", 0)
        assertEquals(a, a)
        assertFalse(a.equals(null))
        assertFalse(a.equals("string"))
    }

    @Test
    fun nextThawSeq_incrementsFromOne() {
        val a = newRecord("com.test.app", 0)
        assertEquals(1, a.nextThawSeq())
        assertEquals(2, a.nextThawSeq())
        assertEquals(3, a.nextThawSeq())
    }

    @Test
    fun reset_clearsFrozenAndRecreatesAppState() {
        val a = newRecord("com.test.app", 0)
        a.setFrozen(true)
        val oldState = a.getAppState()
        a.reset()
        assertFalse(a.isFrozen)
        assertFalse(a.getAppState() === oldState) // appState 重建
    }

    @Test
    fun getPackageNameWithUser_suffixRules() {
        assertEquals("com.test.app", newRecord("com.test.app", 0).getPackageNameWithUser())
        assertEquals("com.test.app:2", newRecord("com.test.app", 2).getPackageNameWithUser())
    }

    @Test
    fun waitingNotificationRunnable_replaceAndClear() {
        val a = newRecord("com.test.app", 0)
        assertNull(a.getWaitingNotificationRunnable())

        val r1 = Runnable { }
        val r2 = Runnable { }
        a.setWaitingNotificationRunnable(r1)
        assertSame(r1, a.getWaitingNotificationRunnable())

        // 替换：旧 callback 被移除（stub 模式下 removeCallbacks 为 no-op，不抛异常），新 callback 生效
        a.setWaitingNotificationRunnable(r2)
        assertSame(r2, a.getWaitingNotificationRunnable())

        a.clearWaitingNotificationRunnable()
        assertNull(a.getWaitingNotificationRunnable())
    }

    @Test
    fun uidAndUserIdExposed() {
        val a = newRecord("com.test.app", 3)
        assertEquals("com.test.app", a.getPackageName())
        assertEquals(3, a.getUserId())
        assertTrue(a.getUid() > 0)
    }
}