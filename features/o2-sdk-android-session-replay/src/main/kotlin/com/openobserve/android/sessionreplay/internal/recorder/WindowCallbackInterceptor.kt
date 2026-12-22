/*
 * Unless explicitly stated otherwise all files in this repository are licensed under the Apache License Version 2.0.
 * This product includes software developed at Datadog (https://www.datadoghq.com/).
 * Copyright 2016-Present Datadog, Inc.
 */

package com.openobserve.android.sessionreplay.internal.recorder

import android.content.Context
import android.view.Window
import com.openobserve.android.api.InternalLogger
import com.openobserve.android.internal.time.TimeProvider
import com.openobserve.android.sessionreplay.ImagePrivacy
import com.openobserve.android.sessionreplay.TextAndInputPrivacy
import com.openobserve.android.sessionreplay.internal.TouchPrivacyManager
import com.openobserve.android.sessionreplay.internal.async.RecordedDataQueueHandler
import com.openobserve.android.sessionreplay.internal.recorder.callback.NoOpWindowCallback
import com.openobserve.android.sessionreplay.internal.recorder.callback.RecorderWindowCallback
import com.openobserve.android.sessionreplay.internal.utils.RumContextProvider
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal class WindowCallbackInterceptor(
    private val recordedDataQueueHandler: RecordedDataQueueHandler,
    private val viewOnDrawInterceptor: ViewOnDrawInterceptor,
    private val timeProvider: TimeProvider,
    private val rumContextProvider: RumContextProvider,
    private val internalLogger: InternalLogger,
    private val imagePrivacy: ImagePrivacy,
    private val textAndInputPrivacy: TextAndInputPrivacy,
    private val touchPrivacyManager: TouchPrivacyManager
) {
    // Values are weak: a wrapper reaches its Window through the Activity it wraps and would pin the key.
    private val wrappedWindows: WeakHashMap<Window, WeakReference<RecorderWindowCallback>> = WeakHashMap()

    fun intercept(windows: List<Window>, appContext: Context) {
        windows.forEach { window ->
            val existing = wrappedWindows[window]?.get()
            if (existing != null) {
                existing.isRecording = true
            } else {
                wrappedWindows[window] = WeakReference(wrapWindowCallback(window, appContext))
            }
        }
    }

    fun stopIntercepting(windows: List<Window>) {
        windows.forEach { unwrapWindowCallback(it) }
    }

    fun stopIntercepting() {
        wrappedWindows.keys.toList().forEach { unwrapWindowCallback(it) }
    }

    private fun wrapWindowCallback(window: Window, appContext: Context): RecorderWindowCallback {
        val toWrap = window.callback ?: NoOpWindowCallback()
        val wrapper = RecorderWindowCallback(
            appContext,
            recordedDataQueueHandler,
            toWrap,
            timeProvider,
            rumContextProvider,
            viewOnDrawInterceptor,
            internalLogger,
            textAndInputPrivacy,
            imagePrivacy,
            touchPrivacyManager
        )
        window.callback = wrapper
        return wrapper
    }

    private fun unwrapWindowCallback(window: Window) {
        val ours = wrappedWindows[window]?.get() ?: return
        if (window.callback === ours) {
            val wrappedCallback = ours.wrappedCallback
            window.callback = if (wrappedCallback !is NoOpWindowCallback) wrappedCallback else null
            wrappedWindows.remove(window)
        } else {
            // Another wrapper sits above ours and cannot be removed safely; mute ours and reuse it on resume.
            ours.isRecording = false
        }
    }
}
