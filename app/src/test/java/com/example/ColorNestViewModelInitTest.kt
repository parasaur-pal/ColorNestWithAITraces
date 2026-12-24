package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.ui.ColorNestViewModel
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ColorNestViewModelInitTest {

    @Test
    fun colorNestViewModel_initializesWithoutImportQueueNpe() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ColorNestViewModel(app)
        assertNotNull(vm.allPages)
        assertNotNull(vm.filteredPages)
    }
}
