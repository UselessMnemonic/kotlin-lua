/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

public open class Throwable(public open val message: String? = null, public open val cause: Throwable? = null)

public open class Error(message: String? = null, cause: Throwable? = null) : Throwable(message, cause)

public open class Exception(message: String? = null, cause: Throwable? = null) : Throwable(message, cause)

public open class RuntimeException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

public open class ArithmeticException(message: String? = null) : RuntimeException(message)

public open class ClassCastException(message: String? = null) : RuntimeException(message)

public open class NullPointerException(message: String? = null) : RuntimeException(message)

public open class IllegalArgumentException(message: String? = null, cause: Throwable? = null) : RuntimeException(message, cause)

public open class IllegalStateException(message: String? = null, cause: Throwable? = null) : RuntimeException(message, cause)

public open class IndexOutOfBoundsException(message: String? = null) : RuntimeException(message)

public open class NumberFormatException(message: String? = null) : IllegalArgumentException(message)

public open class NoWhenBranchMatchedException(message: String? = null, cause: Throwable? = null) : RuntimeException(message, cause)

public open class UninitializedPropertyAccessException(message: String? = null) : RuntimeException(message)
