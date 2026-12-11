package com.benwrk.jabjotjai.ui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.benwrk.jabjotjai.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every screen but the monitor follows the device's direction (decision `0054`), so an icon that points
 * along it turns with it: in a right-to-left language Back points right, and the chevron on Main's card for
 * the running recording points left. The monitor keeps left to right (`MonitorText`), where they stay as drawn.
 * Read as the screens draw them, through Compose's vector resource.
 */
@RunWith(AndroidJUnit4::class)
class IconDirectionTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theIconsThatPointAlongTheDirectionTurnWithIt() {
        val icons = mapOf("ic_arrow_back" to R.drawable.ic_arrow_back, "ic_chevron_right" to R.drawable.ic_chevron_right)
        for ((name, id) in icons) {
            assertTrue("$name is not mirrored right to left", ImageVector.vectorResource(context.theme, context.resources, id).autoMirror)
        }
    }
}
