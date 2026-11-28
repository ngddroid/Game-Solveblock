package com.ngstudio.solveblock

import com.ngstudio.solveblock.core.AdService
import com.ngstudio.solveblock.core.FakeAdService

/** Debug build: any locked level can be unlocked by a (fake) rewarded ad, and the developer panel exists. */
object BuildVariant {
    const val UNLOCK_WITH_AD = true
    const val DEV_TOOLS = true
    fun createAdService(): AdService = FakeAdService()
}
