package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AccountRole
import com.example.data.PhoneUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `phone utils normalizes Arabic digits and validates Iraqi numbers`() {
    assertEquals("07701234567", PhoneUtils.normalizePhoneNumber("٠٧٧٠ ١٢٣-٤٥٦٧"))
    assertTrue(PhoneUtils.isValidPhoneNumber("٠٧٨٠١٢٣٤٥٦٧"))
    assertTrue(PhoneUtils.isValidPhoneNumber("+9647701234567"))
    assertFalse(PhoneUtils.isValidPhoneNumber("12345"))
    assertEquals("0770•••567", PhoneUtils.maskPhoneForBroadcast("07701234567"))
    assertTrue(PhoneUtils.isValidPairingPin(PhoneUtils.generatePairingPin()))
    assertEquals(AccountRole.PARENT, AccountRole.safeFrom("parent"))
    val token = PhoneUtils.generateLinkToken(8)
    assertEquals(8, token.length)
    assertTrue(PhoneUtils.isValidCloudLinkCode(token))
    assertEquals("4821", PhoneUtils.normalizeCloudLinkCode("٤٨٢١"))
    assertTrue(PhoneUtils.isValidCloudLinkCode("4821"))
    assertFalse(PhoneUtils.isValidCloudLinkCode("12"))
  }
}
