package com.example.orthodoxapp

import com.example.orthodoxapp.data.network.DebugApiUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugApiUrlUnitTest {

    @Test
    fun debugPhysicalDevice_usesLanApiUrl() {
        val resolved = DebugApiUrl.resolve(
            isDebug = true,
            defaultBaseUrl = "http://10.0.2.2:5000/api/",
            physicalBaseUrl = "http://172.20.30.98:5000/api/",
            isEmulator = false
        )
        assertEquals("http://172.20.30.98:5000/api/", resolved)
    }

    @Test
    fun debugEmulator_keepsHostLoopbackAlias() {
        val resolved = DebugApiUrl.resolve(
            isDebug = true,
            defaultBaseUrl = "http://10.0.2.2:5000/api/",
            physicalBaseUrl = "http://172.20.30.98:5000/api/",
            isEmulator = true
        )
        assertEquals("http://10.0.2.2:5000/api/", resolved)
    }

    @Test
    fun emulatorDetection_recognizesRanchuImages_andRejectsPhysicalPhones() {
        assertTrue(
            DebugApiUrl.isEmulator(
                fingerprint = "google/sdk_gphone64_x86_64/emu64xa:14/UE1A.230829.036/11228894:userdebug/dev-keys",
                model = "sdk_gphone64_x86_64",
                manufacturer = "Google",
                brand = "google",
                device = "emu64xa",
                product = "sdk_gphone64_x86_64",
                hardware = "ranchu"
            )
        )
        assertFalse(
            DebugApiUrl.isEmulator(
                fingerprint = "samsung/a54xnsxx/a54x:14/UP1A.231005.007/A546BXXS8CXL1:user/release-keys",
                model = "SM-A546B",
                manufacturer = "samsung",
                brand = "samsung",
                device = "a54x",
                product = "a54xnsxx",
                hardware = "s5e8835"
            )
        )
    }
}
