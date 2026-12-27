/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua

/** Bind an external function without a receiver or expose an exported companion operation on its class. */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY)
@Retention(AnnotationRetention.BINARY)
public annotation class LuaStatic

/** Marks an external parameter which the native caller may omit. */
public external val definedExternally: Nothing
