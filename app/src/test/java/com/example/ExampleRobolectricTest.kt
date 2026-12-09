package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read arabic app name and brand strings from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("مناهج اليمن – التعليم الأساسي", context.getString(R.string.app_name))
        assertEquals("مناهج اليمن", context.getString(R.string.brand_title))
        assertEquals("المرحلة الأساسية", context.getString(R.string.brand_subtitle))
    }
}
