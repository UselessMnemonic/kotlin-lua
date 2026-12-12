/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.session

import org.jetbrains.kotlin.analyzer.common.CommonDefaultImportsProvider
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.SessionConfiguration
import org.jetbrains.kotlin.fir.scopes.FirDefaultImportsProviderHolder
import org.jetbrains.kotlin.fir.scopes.impl.FirEnumEntriesSupport

@OptIn(SessionConfiguration::class)
internal sealed class FirLuaSessionFactory : AbstractFirKlibSessionFactory<Nothing?>() {
    object ForMetadata : FirLuaSessionFactory() {
        override val requiresSpecialSetupOfSourceProvidersInHmppCompilation: Boolean
            get() = false

        override val isFactoryForMetadataCompilation: Boolean
            get() = true
    }

    override fun createLibraryContext(configuration: CompilerConfiguration): Nothing? = null

    override fun FirSession.registerLibrarySessionComponents(c: Nothing?) {
        register(FirDefaultImportsProviderHolder.of(CommonDefaultImportsProvider))
    }

    override fun createSourceContext(configuration: CompilerConfiguration): Nothing? = null

    override fun FirSession.registerSourceSessionComponents(c: Nothing?) {
        register(FirEnumEntriesSupport(this))
        register(FirDefaultImportsProviderHolder.of(CommonDefaultImportsProvider))
    }

    // Lua metadata currently uses only the common FIR checkers.
    override fun FirSessionConfigurator.registerPlatformCheckers() {}

    override fun FirSessionConfigurator.registerExtraPlatformCheckers() {}
}
