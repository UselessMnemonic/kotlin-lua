/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.session

import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.SessionConfiguration
import org.jetbrains.kotlin.fir.analysis.lua.checkers.LuaDeclarationCheckers
import org.jetbrains.kotlin.fir.analysis.lua.checkers.LuaExpressionCheckers
import org.jetbrains.kotlin.fir.deserialization.FirTypeDeserializer
import org.jetbrains.kotlin.fir.lua.FirLuaTarget
import org.jetbrains.kotlin.fir.scopes.FirDefaultImportsProviderHolder
import org.jetbrains.kotlin.fir.scopes.impl.FirEnumEntriesSupport
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.resolve.LuaDefaultImportsProvider

@OptIn(SessionConfiguration::class)
sealed class FirLuaSessionFactory : AbstractFirKlibSessionFactory<FirLuaTarget?>() {
    companion object : FirLuaSessionFactory()

    object ForMetadata : FirLuaSessionFactory() {
        override val requiresSpecialSetupOfSourceProvidersInHmppCompilation: Boolean
            get() = false

        override val isFactoryForMetadataCompilation: Boolean
            get() = true
    }

    override fun createFlexibleTypeFactory(session: FirSession): FirTypeDeserializer.FlexibleTypeFactory = LuaFlexibleTypeFactory(session)

    override fun createLibraryContext(configuration: CompilerConfiguration): FirLuaTarget? = createContext(configuration)

    override fun createSourceContext(configuration: CompilerConfiguration): FirLuaTarget? = createContext(configuration)

    private fun createContext(configuration: CompilerConfiguration): FirLuaTarget? {
        if (isFactoryForMetadataCompilation) return null
        return FirLuaTarget(requireNotNull(configuration.luaTarget) { "Lua source compilation requires a dialect" })
    }

    override fun FirSession.registerLibrarySessionComponents(c: FirLuaTarget?) {
        registerLuaComponents(c)
    }

    override fun FirSession.registerSourceSessionComponents(c: FirLuaTarget?) {
        register(FirEnumEntriesSupport(this))
        registerLuaComponents(c)
    }

    private fun FirSession.registerLuaComponents(target: FirLuaTarget?) {
        if (target != null) register(FirLuaTarget::class, target)
        register(FirDefaultImportsProviderHolder.of(LuaDefaultImportsProvider))
    }

    override fun FirSessionConfigurator.registerPlatformCheckers() {
        useCheckers(LuaDeclarationCheckers)
        useCheckers(LuaExpressionCheckers)
    }

    override fun FirSessionConfigurator.registerExtraPlatformCheckers() {}
}
