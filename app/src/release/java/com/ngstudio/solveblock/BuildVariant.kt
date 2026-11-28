package com.ngstudio.solveblock

import com.ngstudio.solveblock.core.AdService
import com.ngstudio.solveblock.core.NoAdService

/** Release build: levels unlock only by finishing the previous one; no ads until a real SDK is added. */
object BuildVariant {
    const val UNLOCK_WITH_AD = false
    const val DEV_TOOLS = false
    fun createAdService(): AdService = NoAdService
}
