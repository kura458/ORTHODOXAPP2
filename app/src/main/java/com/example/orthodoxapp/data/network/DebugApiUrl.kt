package com.example.orthodoxapp.data.network

/**
 * Picks the debug API base URL for the current device.
 * Emulators reach the host PC through 10.0.2.2; physical phones cannot.
 */
object DebugApiUrl {

    fun resolve(
        isDebug: Boolean,
        defaultBaseUrl: String,
        physicalBaseUrl: String,
        isEmulator: Boolean
    ): String {
        if (!isDebug) return defaultBaseUrl
        val physical = physicalBaseUrl.trim()
        return if (isEmulator || physical.isEmpty()) defaultBaseUrl else physical
    }

    fun isEmulator(
        fingerprint: String,
        model: String,
        manufacturer: String,
        brand: String,
        device: String,
        product: String,
        hardware: String
    ): Boolean {
        val fingerprintValue = fingerprint.lowercase()
        val hardwareValue = hardware.lowercase()
        val productValue = product.lowercase()
        val modelValue = model.lowercase()
        val manufacturerValue = manufacturer.lowercase()
        val brandValue = brand.lowercase()
        val deviceValue = device.lowercase()
        val haystack = listOf(model, manufacturer, brand, device, product, hardware)
            .joinToString(" ")
            .lowercase()

        return fingerprintValue.startsWith("generic") ||
            fingerprintValue.startsWith("unknown") ||
            fingerprintValue.contains("emulator") ||
            brandValue.startsWith("generic") ||
            deviceValue.startsWith("generic") ||
            deviceValue.startsWith("emu") ||
            hardwareValue == "goldfish" ||
            hardwareValue == "ranchu" ||
            hardwareValue.contains("vbox") ||
            productValue.contains("sdk") ||
            productValue.contains("emulator") ||
            productValue.contains("simulator") ||
            modelValue.contains("emulator") ||
            modelValue.contains("android sdk built for") ||
            manufacturerValue.contains("genymotion") ||
            haystack.contains("google_sdk")
    }
}
