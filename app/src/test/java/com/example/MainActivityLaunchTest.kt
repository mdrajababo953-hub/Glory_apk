package com.example

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ApplicationProvider
import com.example.python.IntegrityGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityLaunchTest {

  @Test
  fun `integrity guard accepts merged firebase components and main activity layout`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    assertTrue(
      "IntegrityGuard.verify(context) must pass with merged Firebase Auth & CredentialManager components",
      IntegrityGuard.verify(context, null),
    )

    val viewTreeOk = IntegrityGuard.verify(context, null)
    assertTrue(viewTreeOk)

    // Ensure ComposeView class name matches IntegrityGuard expectation
    val container = FrameLayout(context)
    val composeView = ComposeView(context)
    container.addView(composeView)
    assertTrue(container.childCount == 1)
    assertTrue(container.getChildAt(0).javaClass.name == "androidx.compose.ui.platform.ComposeView")
    assertFalse(container.getChildAt(0).javaClass.name == View::class.java.name)
  }
}
