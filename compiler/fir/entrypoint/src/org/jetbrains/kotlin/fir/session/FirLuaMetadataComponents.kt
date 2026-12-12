/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.session

import org.jetbrains.kotlin.analyzer.common.CommonDefaultImportsProvider
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.SessionConfiguration
import org.jetbrains.kotlin.fir.scopes.FirDefaultImportsProviderHolder
import org.jetbrains.kotlin.fir.scopes.impl.FirEnumEntriesSupport

@OptIn(SessionConfiguration::class)
internal object FirLuaMetadataComponents {
    fun FirSession.registerLibrarySessionComponents() {
        register(FirDefaultImportsProviderHolder.of(CommonDefaultImportsProvider))
    }

    fun FirSession.registerSourceSessionComponents() {
        register(FirEnumEntriesSupport(this))
        register(FirDefaultImportsProviderHolder.of(CommonDefaultImportsProvider))
    }
}
