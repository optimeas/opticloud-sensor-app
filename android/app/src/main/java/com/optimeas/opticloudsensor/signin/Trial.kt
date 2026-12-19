package com.optimeas.opticloudsensor.signin

import com.optimeas.opticloudsensor.BuildConfig
import com.optimeas.opticloudsensor.core.api.ServerAddress

/** Where "Try optiCLOUD" is offered (see `docs/spec/onboarding.md`, Availability). */
object Trial {
    /** Switched on for the stores once optiCLOUD can delete accounts and runs free tenants. */
    private const val IN_STORE_BUILDS = false

    fun isOffered(address: ServerAddress): Boolean =
        BuildConfig.DEBUG || (IN_STORE_BUILDS && address == ServerAddress.OFFICIAL)
}
