package com.fastorderpro.core.common

/**
 * Supported driver applications for FASTORDER PRO.
 * Blinkit and Zepto are explicitly excluded per product scope.
 *
 * Package names are maintained in each platform's profile and must be verified
 * against the installed APK on a real Android device before enabling automation.
 */
enum class DriverPlatform(
    val id: String,
    val displayName: String,
    val shortName: String
) {
    RAPIDO(
        id = "rapido",
        displayName = "Rapido Captain",
        shortName = "Rapido"
    ),
    UBER(
        id = "uber",
        displayName = "Uber Driver",
        shortName = "Uber"
    ),
    OLA(
        id = "ola",
        displayName = "Ola Driver",
        shortName = "Ola"
    ),
    NAMMA_YATRI(
        id = "namma_yatri",
        displayName = "Namma Yatri",
        shortName = "Namma Yatri"
    ),
    PORTER(
        id = "porter",
        displayName = "Porter",
        shortName = "Porter"
    )
}
