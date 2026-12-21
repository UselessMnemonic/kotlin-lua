/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.cli

import org.jetbrains.kotlin.cli.common.SessionWithSources
import org.jetbrains.kotlin.cli.common.prepareLuaSessions
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.fir.DependencyListForCliModule
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.lua.luaTarget
import org.jetbrains.kotlin.fir.moduleData
import org.jetbrains.kotlin.fir.scopes.defaultImportsProvider
import org.jetbrains.kotlin.fir.scopes.impl.enumEntriesSupport
import org.jetbrains.kotlin.fir.session.FirLuaSessionFactory
import org.jetbrains.kotlin.lua.config.LuaTarget
import org.jetbrains.kotlin.lua.config.luaTarget
import org.jetbrains.kotlin.lua.resolve.LuaDefaultImportsProvider
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.platform.lua.LuaPlatforms
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LuaFirSessionTest {
    private val name = Name.special("<lua>")

    private fun prepareSessions(target: LuaTarget?, structure: HmppCliModuleStructure? = null): List<SessionWithSources<String>> {
        val configuration = CompilerConfiguration.create()
        if (target != null) configuration.luaTarget = target
        if (structure != null) {
            configuration.hmppModuleStructure = structure
            configuration.languageVersionSettings = LanguageVersionSettingsImpl(
                LanguageVersion.LATEST_STABLE,
                ApiVersion.LATEST_STABLE,
                specificFeatures = mapOf(LanguageFeature.MultiPlatformProjects to LanguageFeature.State.ENABLED),
            )
        }
        return prepareLuaSessions(
            files = structure?.modules?.flatMap { it.sources } ?: listOf("Seating.kt"),
            configuration = configuration,
            rootModuleName = name,
            resolvedLibraries = emptyList(),
            libraryList = DependencyListForCliModule.build(name),
            extensionRegistrars = emptyList(),
            isCommonSource = { false },
            fileBelongsToModule = { file, module -> structure?.getModuleNameForSource(file) == module },
        )
    }

    @Test
    fun dialectIsLocalToSourceAndLibrarySessions() {
        val sessions = LuaTarget.entries.associateWith { prepareSessions(it).single().session }
        for ([target, source] in sessions) {
            assertEquals(FirSession.Kind.Source, source.kind)
            assertSame(LuaPlatforms.defaultLuaPlatform, source.moduleData.platform)
            assertSame(source, source.enumEntriesSupport.session)
            val library = source.moduleData.dependencies.single().session
            assertEquals(FirSession.Kind.Library, library.kind)
            for (session in listOf(source, library)) {
                assertSame(target, session.luaTarget)
                assertSame(LuaDefaultImportsProvider, session.defaultImportsProvider)
            }
        }
    }

    @Test
    fun commonAndLuaSourcesKeepTheirModuleRelationship() {
        val common = HmppCliModule("commonMain", setOf("Reservations.kt"))
        val lua = HmppCliModule("luaMain", setOf("Seating.kt"))
        val structure = HmppCliModuleStructure(listOf(common, lua), mapOf(lua to listOf(common)), emptyMap(), emptyMap())
        for (target in LuaTarget.entries) {
            val [shared, leaf] = prepareSessions(target, structure)
            assertEquals(common.sources, shared.files.toSet())
            assertEquals(lua.sources, leaf.files.toSet())
            assertTrue(shared.session.moduleData.isCommon)
            assertFalse(leaf.session.moduleData.isCommon)
            assertSame(shared.session.moduleData, leaf.session.moduleData.dependsOnDependencies.single())
            assertSame(target, leaf.session.luaTarget)
        }
    }

    @Test
    fun metadataDoesNotRequireOrInheritADialect() {
        val configuration = CompilerConfiguration.create()
        for (target in listOf(null) + LuaTarget.entries) {
            if (target != null) configuration.luaTarget = target
            val session = FirLuaSessionFactory.ForMetadata.createSharedLibrarySession(name, configuration, emptyList())
            assertNull(session.luaTarget)
            assertSame(LuaDefaultImportsProvider, session.defaultImportsProvider)
        }
    }

    @Test
    fun sourceCompilationRequiresDialect() {
        assertThrows(IllegalArgumentException::class.java) { prepareSessions(null) }
    }
}
