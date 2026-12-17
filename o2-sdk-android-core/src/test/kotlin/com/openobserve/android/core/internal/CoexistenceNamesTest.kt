/*
 * Licensed under the Apache License Version 2.0.
 * Copyright OpenObserve.
 */

package com.openobserve.android.core.internal

import android.content.Context
import android.content.SharedPreferences
import com.openobserve.android.internal.data.SharedPreferencesStorage
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.util.Locale

/**
 * Names that are device-, app- or process-global must not equal the upstream vendor's SDK names
 * (#18148), or the two SDKs collide when installed in the same app.
 */
internal class CoexistenceNamesTest {

    // `datadog`, or a `dd` token followed by `_`, `-` or `.`.
    private val vendorName = Regex("datadog|(^|[^a-z0-9])dd[_.-]", RegexOption.IGNORE_CASE)

    @Test
    fun `M not use the vendor name W SharedPreferencesStorage opens its file`() {
        // Given
        val mockContext = mock<Context>()
        val mockPrefs = mock<SharedPreferences>()
        whenever(mockContext.getSharedPreferences(any(), eq(Context.MODE_PRIVATE))) doReturn mockPrefs
        val nameCaptor = argumentCaptor<String>()

        // When
        SharedPreferencesStorage(mockContext)

        // Then
        verify(mockContext).getSharedPreferences(nameCaptor.capture(), eq(Context.MODE_PRIVATE))
        assertThat(nameCaptor.firstValue).isNotEmpty().doesNotContainPattern(vendorName.toPattern())
    }

    @Test
    fun `M not use the vendor name W storage directory name is formatted`() {
        // When
        val dirName = CoreFeature.OPENOBSERVE_STORAGE_DIR_NAME.format(Locale.US, "a1b2c3")

        // Then
        assertThat(dirName).isEqualTo("openobserve-a1b2c3")
        assertThat(dirName).doesNotContainPattern(vendorName.toPattern())
    }

    @Test
    fun `M not use the vendor name W build id asset name and missing-info message`() {
        assertThat(CoreFeature.BUILD_ID_FILE_NAME).isEqualTo("openobserve.buildId")
        assertThat(CoreFeature.BUILD_ID_FILE_NAME).doesNotContainPattern(vendorName.toPattern())
        assertThat(CoreFeature.BUILD_ID_IS_MISSING_INFO_MESSAGE)
            .contains(CoreFeature.BUILD_ID_FILE_NAME)
            .doesNotContainPattern(vendorName.toPattern())
    }
}
