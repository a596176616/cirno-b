package nep.timeline.cirno.entity

import android.os.IBinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito

class AppStateTest {
    private lateinit var state: AppState

    @Before
    fun setUp() {
        state = AppState(Mockito.mock(AppRecord::class.java))
    }

    @Test
    fun setVisible_changesOnceAndDeduplicates() {
        assertFalse(state.isVisible)
        assertTrue(state.setVisible(true))
        assertTrue(state.isVisible)
        assertFalse(state.setVisible(true))
        assertTrue(state.setVisible(false))
        assertFalse(state.isVisible)
    }

    @Test
    fun setLocation_changesOnceAndDeduplicates() {
        assertFalse(state.isLocation)
        assertTrue(state.setLocation(true))
        assertTrue(state.isLocation)
        assertFalse(state.setLocation(true))
    }

    @Test
    fun setAudio_changesOnceAndDeduplicates() {
        assertFalse(state.isAudio)
        assertTrue(state.setAudio(true))
        assertTrue(state.isAudio)
        assertFalse(state.setAudio(true))
    }

    @Test
    fun setRecording_changesOnceAndDeduplicates() {
        assertFalse(state.isRecording)
        assertTrue(state.setRecording(true))
        assertTrue(state.isRecording)
        assertFalse(state.setRecording(true))
    }

    @Test
    fun setVpn_changesOnceAndDeduplicates() {
        assertFalse(state.isVpn)
        assertTrue(state.setVpn(true))
        assertTrue(state.isVpn)
        assertFalse(state.setVpn(true))
    }

    @Test
    fun setNetworkActive_changesOnceAndDeduplicates() {
        assertFalse(state.isNetworkActive)
        assertTrue(state.setNetworkActive(true))
        assertTrue(state.isNetworkActive)
        assertFalse(state.setNetworkActive(true))
    }

    @Test
    fun setWaitingNotification_changesOnceAndDeduplicates() {
        assertFalse(state.isWaitingNotification)
        assertTrue(state.setWaitingNotification(true))
        assertTrue(state.isWaitingNotification)
        assertFalse(state.setWaitingNotification(true))
    }

    @Test
    fun addRemoveActivity_lastRemoveFlipsVisibility() {
        val a = Mockito.mock(IBinder::class.java)
        val b = Mockito.mock(IBinder::class.java)

        assertTrue(state.addActivity(a))   // 首个 activity → 前台
        assertTrue(state.isVisible)
        assertFalse(state.addActivity(a))  // 重复 add → 无变化
        assertFalse(state.addActivity(b))  // 已可见，集合新增但状态不变 → false

        assertFalse(state.removeActivity(a)) // 还有 b → 仍前台
        assertTrue(state.isVisible)
        assertFalse(state.removeActivity(a)) // 重复 remove → 无变化
        assertTrue(state.removeActivity(b))  // 最后一个 → 后台
        assertFalse(state.isVisible)
        assertFalse(state.removeActivity(b)) // 空集合再 remove → 无变化
    }

    @Test
    fun addRemoveLocationListener_lastRemoveFlipsLocation() {
        val l1 = Mockito.mock(IBinder::class.java)
        val l2 = Mockito.mock(IBinder::class.java)

        assertTrue(state.addLocationListener(l1))
        assertTrue(state.isLocation)
        assertFalse(state.addLocationListener(l2)) // 已定位，集合新增但状态不变
        assertFalse(state.removeLocationListener(l1)) // 还有 l2
        assertTrue(state.isLocation)
        assertTrue(state.removeLocationListener(l2))
        assertFalse(state.isLocation)
    }

    @Test
    fun addRemoveAudioInterface_lastRemoveFlipsAudio() {
        assertTrue(state.addAudioInterface(1))
        assertTrue(state.isAudio)
        assertFalse(state.addAudioInterface(1)) // 重复
        assertFalse(state.addAudioInterface(2)) // 已音频中
        assertFalse(state.removeAudioInterface(1)) // 还有 2
        assertTrue(state.isAudio)
        assertTrue(state.removeAudioInterface(2))
        assertFalse(state.isAudio)
    }

    @Test
    fun addRemoveRecordingId_lastRemoveFlipsRecording() {
        assertTrue(state.addRecordingId(100))
        assertFalse(state.addRecordingId(101)) // 已录音中，集合新增但状态不变 → false
        assertTrue(state.isRecording)

        assertFalse(state.removeRecordingId(100)) // 移除后还有 101 → 不翻转
        assertTrue(state.isRecording)
        assertFalse(state.removeRecordingId(100)) // 重复移除不存在 → false
        assertTrue(state.removeRecordingId(101))  // 最后一个 → 翻转
        assertFalse(state.isRecording)
    }

    @Test
    fun addCameraId_nullRejectedAndLastRemoveFlipsCamera() {
        assertFalse(state.addCameraId(null))
        assertFalse(state.isCamera)

        assertTrue(state.addCameraId("cam-1"))
        assertTrue(state.isCamera)
        assertFalse(state.addCameraId("cam-1")) // 重复
        assertFalse(state.removeCameraId(null))

        assertFalse(state.removeCameraId("cam-2")) // 不存在的 id
        assertTrue(state.removeCameraId("cam-1"))  // 最后一个 → 关闭
        assertFalse(state.isCamera)
    }

    @Test
    fun clearCameraIds_clearsOnlyWhenNonEmpty() {
        assertFalse(state.clearCameraIds()) // 空 → false
        state.addCameraId("cam-1")
        assertTrue(state.clearCameraIds())
        assertFalse(state.isCamera)
        assertFalse(state.clearCameraIds())
    }

    @Test
    fun saveRestore_roundTripPreservesState() {
        state.setVisible(true)
        state.setAudio(true)
        state.setVpn(true)
        state.setNetworkActive(true)
        state.setWaitingNotification(true)
        state.addCameraId("cam-x")

        val saved = state.saveState()
        val restored = AppState(Mockito.mock(AppRecord::class.java))
        restored.restoreState(saved)

        assertTrue(restored.isVisible)
        assertTrue(restored.isAudio)
        assertTrue(restored.isVpn)
        assertTrue(restored.isNetworkActive)
        assertFalse(restored.isWaitingNotification) // 关键：waitingNotification 不恢复
        assertTrue(restored.isCamera)
    }

    @Test
    fun restoreState_emptyMapDoesNotCrash() {
        val restored = AppState(Mockito.mock(AppRecord::class.java))
        restored.restoreState(mapOf<String, Any>())
        assertFalse(restored.isVisible)
        assertFalse(restored.isCamera)
        assertFalse(restored.isWaitingNotification)
    }

    @Test
    fun restoreState_nullMapDoesNotCrash() {
        val restored = AppState(Mockito.mock(AppRecord::class.java))
        restored.restoreState(null)
        assertFalse(restored.isVisible)
    }

    @Test
    fun restoreState_booleanOrNonEmptyCollection() {
        val restored = AppState(Mockito.mock(AppRecord::class.java))
        // 保存 visible=false 但 activities 非空 → 恢复后 visible 应为 true（集合兜底）
        val saved = mutableMapOf<String, Any>()
        saved["activities"] = listOf(Mockito.mock(IBinder::class.java))
        saved["visible"] = false
        saved["location"] = false
        saved["audio"] = false
        saved["recording"] = false
        saved["camera"] = false
        saved["vpn"] = false
        saved["networkActive"] = false
        saved["waitingNotification"] = true
        restored.restoreState(saved)
        assertTrue(restored.isVisible)
        assertFalse(restored.isWaitingNotification)
    }
}