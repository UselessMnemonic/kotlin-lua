/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.internal.UsedFromCompilerGeneratedCode
import kotlin.reflect.KClass
import kotlin.reflect.KClassImpl

@UsedFromCompilerGeneratedCode
internal fun createKClass(simpleName: String?, predicate: (Any?) -> Boolean): KClass<Any> =
    KClassImpl(simpleName, predicate)
