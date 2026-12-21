/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.lua

import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.lua.config.LuaTarget

class FirLuaTarget(val target: LuaTarget) : FirSessionComponent

private val FirSession.luaTargetComponent: FirLuaTarget? by FirSession.nullableSessionComponentAccessor()

/** Metadata analysis has no output dialect. */
val FirSession.luaTarget: LuaTarget?
    get() = luaTargetComponent?.target
