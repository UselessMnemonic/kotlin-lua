/*
 * Copyright 2010-2020 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

// Lazy declarations from common/src/kotlin/KotlinH.kt until Lua also supplies the floating-point bit APIs.
public expect fun <T> lazy(initializer: () -> T): Lazy<T>

public expect fun <T> lazy(mode: LazyThreadSafetyMode, initializer: () -> T): Lazy<T>

@Deprecated("Synchronization on Any? object is supported only in Kotlin/JVM.", ReplaceWith("lazy(initializer)"))
@DeprecatedSinceKotlin(warningSince = "1.9", errorSince = "2.1")
public expect fun <T> lazy(lock: Any?, initializer: () -> T): Lazy<T>
