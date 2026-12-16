package com.gskumar.personalledger

import com.gskumar.personalledger.data.AppLockHelper
import com.gskumar.personalledger.data.AppLockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockHelperTest {

    @Test
    fun pinValidationAndHashing_worksCorrectly() {
        assertFalse(AppLockHelper.isValidPin("123"))
        assertFalse(AppLockHelper.isValidPin("1234567"))
        assertFalse(AppLockHelper.isValidPin("12a4"))
        assertTrue(AppLockHelper.isValidPin("1234"))
        assertTrue(AppLockHelper.isValidPin("123456"))

        val hash = AppLockHelper.hashSecret("2580")
        assertTrue(AppLockHelper.verifySecret("2580", hash))
        assertFalse(AppLockHelper.verifySecret("0000", hash))
        assertNotEquals("2580", hash)
    }

    @Test
    fun patternValidationAndEncoding_worksCorrectly() {
        assertFalse(AppLockHelper.isValidPattern(listOf(0, 1, 2)))
        assertFalse(AppLockHelper.isValidPattern(listOf(0, 1, 1, 2)))
        assertTrue(AppLockHelper.isValidPattern(listOf(0, 1, 2, 5)))

        val encoded = AppLockHelper.encodePattern(listOf(0, 4, 8, 7))
        assertEquals("0-4-8-7", encoded)
        val hash = AppLockHelper.hashSecret(encoded)
        assertTrue(AppLockHelper.verifySecret("0-4-8-7", hash))
        assertEquals(AppLockType.PATTERN, AppLockType.fromWire("pattern"))
    }
}
