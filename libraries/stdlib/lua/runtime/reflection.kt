/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.internal.UsedFromCompilerGeneratedCode
import kotlin.reflect.KClass
import kotlin.reflect.KClassImpl

@UsedFromCompilerGeneratedCode
internal fun createKClass(
    simpleName: String?,
    predicate: (Any?) -> Boolean,
    associatedObject: ((KClass<*>) -> Any?)?,
): KClass<Any> =
    KClassImpl(simpleName, predicate, associatedObject)

// Keep the implementation out of kotlin.internal. FIR looks up a single declaration there,
// and the common metadata KLIB already supplies it.
@UsedFromCompilerGeneratedCode
internal fun throwNoWhenBranchMatchedException(subject: Any, classifier: KClass<*>?): Nothing {
    throw NoWhenBranchMatchedException("No branch matched for subject: ${classifier?.simpleName ?: subject}")
}

@UsedFromCompilerGeneratedCode
internal fun unsupportedLocalPropertyAccess(): Nothing =
    throw UnsupportedOperationException("Not supported for local property reference.")

@UsedFromCompilerGeneratedCode
internal fun throwKotlinNothingValueException(): Nothing =
    throw KotlinNothingValueException()
