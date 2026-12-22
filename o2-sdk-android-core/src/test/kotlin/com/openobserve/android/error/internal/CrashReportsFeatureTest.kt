/*
 * Unless explicitly stated otherwise all files in this repository are licensed under the Apache License Version 2.0.
 * This product includes software developed at Datadog (https://www.datadoghq.com/).
 * Copyright 2016-Present Datadog, Inc.
 */

package com.openobserve.android.error.internal

import android.app.Application
import com.openobserve.android.api.feature.FeatureSdkCore
import com.openobserve.android.utils.config.ApplicationContextTestConfiguration
import com.openobserve.android.utils.forge.Configurator
import com.openobserve.tools.unit.annotations.TestConfigurationsProvider
import com.openobserve.tools.unit.extensions.TestConfigurationExtension
import com.openobserve.tools.unit.extensions.config.TestConfiguration
import fr.xgouchet.elmyr.junit5.ForgeConfiguration
import fr.xgouchet.elmyr.junit5.ForgeExtension
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.junit.jupiter.api.extension.Extensions
import org.mockito.Mock
import org.mockito.junit.jupiter.MockitoExtension
import org.mockito.junit.jupiter.MockitoSettings
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.quality.Strictness

@Extensions(
    ExtendWith(MockitoExtension::class),
    ExtendWith(ForgeExtension::class),
    ExtendWith(TestConfigurationExtension::class)
)
@MockitoSettings(strictness = Strictness.LENIENT)
@ForgeConfiguration(Configurator::class)
internal class CrashReportsFeatureTest {

    private lateinit var testedFeature: CrashReportsFeature

    @Mock
    lateinit var mockSdkCore: FeatureSdkCore

    var jvmExceptionHandler: Thread.UncaughtExceptionHandler? = null

    @BeforeEach
    fun `set up crash reports`() {
        testedFeature = CrashReportsFeature(mockSdkCore)
        jvmExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()
    }

    @AfterEach
    fun `tear down crash reports`() {
        Thread.setDefaultUncaughtExceptionHandler(jvmExceptionHandler)
        testedFeature.originalUncaughtExceptionHandler = jvmExceptionHandler
    }

    @Test
    fun `M register crash handler W initialize`() {
        // When
        testedFeature.onInitialize(appContext.mockInstance)

        // Then
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        assertThat(handler)
            .isInstanceOf(OpenObserveExceptionHandler::class.java)
    }

    @Test
    fun `M restore original crash handler W onStop()`() {
        // Given
        val mockOriginalHandler: Thread.UncaughtExceptionHandler = mock()
        Thread.setDefaultUncaughtExceptionHandler(mockOriginalHandler)

        // When
        testedFeature.onInitialize(appContext.mockInstance)
        testedFeature.onStop()

        // Then
        val finalHandler = Thread.getDefaultUncaughtExceptionHandler()
        assertThat(finalHandler).isSameAs(mockOriginalHandler)
    }

    @Test
    fun `M keep chained handler and delegate only W onStop() {another handler on top}`() {
        // Given
        val mockOriginalHandler: Thread.UncaughtExceptionHandler = mock()
        val mockOtherHandler: Thread.UncaughtExceptionHandler = mock()
        val thread = Thread.currentThread()
        val error = RuntimeException("boom")
        Thread.setDefaultUncaughtExceptionHandler(mockOriginalHandler)
        testedFeature.onInitialize(appContext.mockInstance)
        val ourHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(mockOtherHandler)

        // When
        testedFeature.onStop()
        ourHandler?.uncaughtException(thread, error)

        // Then
        assertThat(Thread.getDefaultUncaughtExceptionHandler()).isSameAs(mockOtherHandler)
        verify(mockOriginalHandler).uncaughtException(thread, error)
        verify(mockSdkCore, never()).getFeature(any())
    }

    @Test
    fun `M register a new handler and restore the chained one W restart after onStop() {another handler on top}`() {
        // Given
        val mockOtherHandler: Thread.UncaughtExceptionHandler = mock()
        testedFeature.onInitialize(appContext.mockInstance)
        val firstHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler(mockOtherHandler)
        testedFeature.onStop()
        val restartedFeature = CrashReportsFeature(mockSdkCore)

        // When
        restartedFeature.onInitialize(appContext.mockInstance)

        // Then
        val restartedHandler = Thread.getDefaultUncaughtExceptionHandler()
        assertThat(restartedHandler).isInstanceOf(OpenObserveExceptionHandler::class.java)
        assertThat(restartedHandler).isNotSameAs(firstHandler)

        // When
        restartedFeature.onStop()

        // Then
        assertThat(Thread.getDefaultUncaughtExceptionHandler()).isSameAs(mockOtherHandler)
    }

    companion object {
        val appContext = ApplicationContextTestConfiguration(Application::class.java)

        @TestConfigurationsProvider
        @JvmStatic
        fun getTestConfigurations(): List<TestConfiguration> {
            return listOf(appContext)
        }
    }
}
