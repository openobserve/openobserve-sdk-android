/*
 * Unless explicitly stated otherwise all files in this repository are licensed under the Apache License Version 2.0.
 * This product includes software developed at Datadog (https://www.datadoghq.com/).
 * Copyright 2016-Present Datadog, Inc.
 */

package com.openobserve.android.sessionreplay.internal.recorder

import android.app.Activity
import android.content.res.Resources
import android.util.DisplayMetrics
import android.view.MotionEvent
import android.view.View
import android.view.Window
import com.openobserve.android.api.InternalLogger
import com.openobserve.android.internal.utils.FixedWindowCallback
import com.openobserve.android.sessionreplay.ImagePrivacy
import com.openobserve.android.sessionreplay.TextAndInputPrivacy
import com.openobserve.android.sessionreplay.forge.ForgeConfigurator
import com.openobserve.android.sessionreplay.internal.TouchPrivacyManager
import com.openobserve.android.sessionreplay.internal.async.RecordedDataQueueHandler
import com.openobserve.android.sessionreplay.internal.recorder.callback.NoOpWindowCallback
import com.openobserve.android.sessionreplay.internal.recorder.callback.RecorderWindowCallback
import com.openobserve.android.sessionreplay.internal.utils.RumContextProvider
import fr.xgouchet.elmyr.Forge
import fr.xgouchet.elmyr.annotation.Forgery
import fr.xgouchet.elmyr.junit5.ForgeConfiguration
import fr.xgouchet.elmyr.junit5.ForgeExtension
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.extension.Extensions
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.junit.jupiter.MockitoSettings
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.mockito.quality.Strictness
import java.util.LinkedList

@Extensions(
    ExtendWith(MockitoExtension::class),
    ExtendWith(ForgeExtension::class)
)
@MockitoSettings(strictness = Strictness.LENIENT)
@ForgeConfiguration(ForgeConfigurator::class)
internal class WindowCallbackInterceptorTest {

    private lateinit var testedInterceptor: WindowCallbackInterceptor

    @Mock
    lateinit var mockViewOnDrawInterceptor: ViewOnDrawInterceptor

    @Mock
    lateinit var mockRecordedDataQueueHandler: RecordedDataQueueHandler

    @Mock
    lateinit var mockRumContextProvider: RumContextProvider

    @Mock
    lateinit var mockTouchPrivacyManager: TouchPrivacyManager

    @Mock
    lateinit var mockInternalLogger: InternalLogger

    @Forgery
    lateinit var fakeTextAndInputPrivacy: TextAndInputPrivacy

    @Forgery
    lateinit var fakeImagePrivacy: ImagePrivacy

    private lateinit var fakeWindowsList: List<Window>

    private lateinit var mockActivity: Activity

    @BeforeEach
    fun `set up`(forge: Forge) {
        mockActivity = forge.aMockedActivity()
        fakeWindowsList = forge.aMockedWindowsList()
        testedInterceptor = WindowCallbackInterceptor(
            recordedDataQueueHandler = mockRecordedDataQueueHandler,
            viewOnDrawInterceptor = mockViewOnDrawInterceptor,
            timeProvider = mock(),
            rumContextProvider = mockRumContextProvider,
            internalLogger = mockInternalLogger,
            imagePrivacy = fakeImagePrivacy,
            textAndInputPrivacy = fakeTextAndInputPrivacy,
            touchPrivacyManager = mockTouchPrivacyManager
        )
    }

    @Test
    fun `M register the RecorderWindowCallback W intercept()`() {
        // When
        testedInterceptor.intercept(fakeWindowsList, mockActivity)

        // Then
        fakeWindowsList.forEach {
            val captor = argumentCaptor<Window.Callback>()
            verify(it).callback = captor.capture()
            assertThat(captor.firstValue).isInstanceOf(RecorderWindowCallback::class.java)
            assertThat((captor.firstValue as RecorderWindowCallback).wrappedCallback)
                .isEqualTo(it.callback)
        }
    }

    @Test
    fun `M register the RecorderWindowCallback W intercept{default callback is null}`() {
        // Given
        fakeWindowsList.forEach {
            whenever(it.callback).thenReturn(null)
        }

        // When
        testedInterceptor.intercept(fakeWindowsList, mockActivity)

        // Then
        fakeWindowsList.forEach {
            val captor = argumentCaptor<Window.Callback>()
            verify(it).callback = captor.capture()
            assertThat(captor.firstValue).isInstanceOf(RecorderWindowCallback::class.java)
            assertThat((captor.firstValue as RecorderWindowCallback).wrappedCallback)
                .isInstanceOf(NoOpWindowCallback::class.java)
        }
    }

    @Test
    fun `M remove the RecorderWindowCallback W stopIntercepting(windows){default is not null}`() {
        // Given
        val defaultCallbacks = LinkedList<Window.Callback>()
        fakeWindowsList.forEach {
            defaultCallbacks.add(it.callback)
        }
        testedInterceptor.intercept(fakeWindowsList, mockActivity)
        fakeWindowsList.forEach {
            defaultCallbacks.add(it.callback)
            val startRecordingCapture = argumentCaptor<Window.Callback>()
            verify(it).callback = startRecordingCapture.capture()
            assertThat(startRecordingCapture.firstValue)
                .isInstanceOf(RecorderWindowCallback::class.java)
            whenever(it.callback).thenReturn(startRecordingCapture.firstValue)
        }

        // When
        testedInterceptor.stopIntercepting(fakeWindowsList)

        // Then
        fakeWindowsList.forEach {
            val stopRecordingCaptureTarget = argumentCaptor<Window.Callback>()
            verify(it, times(2)).callback = stopRecordingCaptureTarget.capture()
            assertThat(stopRecordingCaptureTarget.secondValue)
                .isSameAs(defaultCallbacks.removeFirst())
        }
    }

    @Test
    fun `M remove the RecorderWindowCallback W stopIntercepting(){default is not null}`() {
        // Given
        val defaultCallbacks = LinkedList<Window.Callback>()
        fakeWindowsList.forEach {
            defaultCallbacks.add(it.callback)
        }
        testedInterceptor.intercept(fakeWindowsList, mockActivity)
        fakeWindowsList.forEach {
            val startRecordingCapture = argumentCaptor<Window.Callback>()
            verify(it).callback = startRecordingCapture.capture()
            assertThat(startRecordingCapture.firstValue)
                .isInstanceOf(RecorderWindowCallback::class.java)
            whenever(it.callback).thenReturn(startRecordingCapture.firstValue)
        }

        // When
        testedInterceptor.stopIntercepting()

        // Then
        fakeWindowsList.forEach {
            val stopRecordingCaptureTarget = argumentCaptor<Window.Callback>()
            verify(it, times(2)).callback = stopRecordingCaptureTarget.capture()
            assertThat(stopRecordingCaptureTarget.secondValue)
                .isSameAs(defaultCallbacks.removeFirst())
        }
    }

    @Test
    fun `M remove the RecorderWindowCallback W stopIntercepting(windows){default was null}`() {
        // Given
        fakeWindowsList.forEach {
            whenever(it.callback).thenReturn(null)
        }
        testedInterceptor.intercept(fakeWindowsList, mockActivity)
        fakeWindowsList.forEach {
            val startRecordingCapture = argumentCaptor<Window.Callback>()
            verify(it).callback = startRecordingCapture.capture()
            assertThat(startRecordingCapture.firstValue)
                .isInstanceOf(RecorderWindowCallback::class.java)
            whenever(it.callback).thenReturn(startRecordingCapture.firstValue)
        }

        // When
        testedInterceptor.stopIntercepting(fakeWindowsList)

        // Then
        fakeWindowsList.forEach {
            val stopRecordingCaptureTarget = argumentCaptor<Window.Callback>()
            verify(it, times(2)).callback = stopRecordingCaptureTarget.capture()
            assertThat(stopRecordingCaptureTarget.secondValue).isNull()
        }
    }

    @Test
    fun `M remove the RecorderWindowCallback W stopRecording(){default was null}`() {
        // Given
        fakeWindowsList.forEach {
            whenever(it.callback).thenReturn(null)
        }
        testedInterceptor.intercept(fakeWindowsList, mockActivity)
        fakeWindowsList.forEach {
            val startRecordingCapture = argumentCaptor<Window.Callback>()
            verify(it).callback = startRecordingCapture.capture()
            assertThat(startRecordingCapture.firstValue)
                .isInstanceOf(RecorderWindowCallback::class.java)
            whenever(it.callback).thenReturn(startRecordingCapture.firstValue)
        }

        // When
        testedInterceptor.stopIntercepting()

        // Then
        fakeWindowsList.forEach {
            val stopRecordingCaptureTarget = argumentCaptor<Window.Callback>()
            verify(it, times(2)).callback = stopRecordingCaptureTarget.capture()
            assertThat(stopRecordingCaptureTarget.secondValue).isNull()
        }
    }

    @Test
    fun `M do nothing W stopIntercepting(windows){window callback was not wrapped}`() {
        // When
        testedInterceptor.stopIntercepting(fakeWindowsList)

        // Then
        fakeWindowsList.forEach {
            verify(it, never()).callback = any()
        }
    }

    @Test
    fun `M do nothing W stopIntercepting(){window callback was not wrapped and was null}`() {
        // When
        testedInterceptor.stopIntercepting()

        // Then
        fakeWindowsList.forEach {
            verify(it, never()).callback = any()
        }
    }

    @Test
    fun `M wrap once W intercept() {called repeatedly}`() {
        // Given
        val window = aWindowWithRealCallback()

        // When
        testedInterceptor.intercept(listOf(window), mockActivity)
        testedInterceptor.intercept(listOf(window), mockActivity)
        testedInterceptor.intercept(listOf(window), mockActivity)

        // Then
        assertThat(countRecorderCallbacks(window.callback)).isEqualTo(1)
    }

    @Test
    fun `M wrap once W intercept() {another wrapper buried ours between stop and resume}`() {
        // Given
        val window = aWindowWithRealCallback()
        testedInterceptor.intercept(listOf(window), mockActivity)
        window.callback = ForeignWrapper(window.callback)

        // When
        repeat(3) {
            testedInterceptor.stopIntercepting()
            testedInterceptor.intercept(listOf(window), mockActivity)
        }

        // Then
        assertThat(countRecorderCallbacks(window.callback)).isEqualTo(1)
    }

    @Test
    fun `M mute ours and re-enable it W stopIntercepting() then intercept() {another wrapper buried ours}`() {
        // Given
        val window = aWindowWithRealCallback()
        val inner = window.callback
        testedInterceptor.intercept(listOf(window), mockActivity)
        val ours = window.callback as RecorderWindowCallback
        window.callback = ForeignWrapper(ours)

        // When
        testedInterceptor.stopIntercepting()

        // Then
        assertThat(ours.isRecording).isFalse()
        val event: MotionEvent = mock()
        ours.dispatchTouchEvent(event)
        verify(mockTouchPrivacyManager, never()).shouldRecordTouch(any())
        verify(inner)?.dispatchTouchEvent(event)

        // When
        testedInterceptor.intercept(listOf(window), mockActivity)

        // Then
        assertThat(ours.isRecording).isTrue()
    }

    @Test
    fun `M mute ours and wrap once W stopIntercepting(windows) then intercept() {another wrapper buried ours}`() {
        // Given
        val window = aWindowWithRealCallback()
        testedInterceptor.intercept(listOf(window), mockActivity)
        val ours = window.callback as RecorderWindowCallback
        val foreign = ForeignWrapper(ours)
        window.callback = foreign

        // When
        testedInterceptor.stopIntercepting(listOf(window))

        // Then
        assertThat(ours.isRecording).isFalse()
        assertThat(window.callback).isSameAs(foreign)

        // When
        repeat(2) {
            testedInterceptor.stopIntercepting(listOf(window))
            testedInterceptor.intercept(listOf(window), mockActivity)
        }

        // Then
        assertThat(ours.isRecording).isTrue()
        assertThat(countRecorderCallbacks(window.callback)).isEqualTo(1)
    }

    // region Internal

    private fun aWindowWithRealCallback(): Window {
        var current: Window.Callback? = mock()
        val mockDecorView: View = mock()
        whenever(mockDecorView.viewTreeObserver).thenReturn(mock())
        val window: Window = mock()
        whenever(window.decorView).thenReturn(mockDecorView)
        whenever(window.callback).thenAnswer { current }
        doAnswer { invocation ->
            current = invocation.getArgument(0)
            null
        }.whenever(window).setCallback(any())
        return window
    }

    private fun countRecorderCallbacks(start: Window.Callback?): Int {
        var count = 0
        var cursor = start
        while (cursor != null) {
            cursor = when (cursor) {
                is RecorderWindowCallback -> {
                    count++
                    cursor.wrappedCallback
                }
                is ForeignWrapper -> cursor.inner
                else -> null
            }
        }
        return count
    }

    private class ForeignWrapper(val inner: Window.Callback) : FixedWindowCallback(inner)

    private fun Forge.aMockedActivity(): Activity {
        val mockActivity: Activity = mock()
        val fakeDensity = aPositiveFloat()
        val displayMetrics = DisplayMetrics().apply { density = fakeDensity }
        val mockResources: Resources = mock {
            whenever(it.displayMetrics).thenReturn(displayMetrics)
        }
        whenever(mockActivity.resources).thenReturn(mockResources)
        return mockActivity
    }

    private fun Forge.aMockedWindowsList(): List<Window> {
        return aList {
            mock {
                val mockDecorView: View = mock()
                whenever(mockDecorView.viewTreeObserver).thenReturn(mock())
                whenever(it.decorView).thenReturn(mockDecorView)
                whenever(it.callback).thenReturn(mock())
            }
        }
    }

    // endregion
}
