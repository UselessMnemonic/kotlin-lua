/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

// Match the common constructor signatures in KLIBs. Keep a callable primary
// constructor for exceptions allocated by compiler-generated Lua.
public open class Error(message: String?, cause: Throwable?) : Throwable(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class Exception(message: String?, cause: Throwable?) : Throwable(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class RuntimeException(message: String?, cause: Throwable?) : Exception(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class IllegalArgumentException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class IllegalStateException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class IndexOutOfBoundsException(message: String?) : RuntimeException(message) {
    public constructor() : this(null)
}

public open class NumberFormatException(message: String?) : IllegalArgumentException(message) {
    public constructor() : this(null)
}

public open class NullPointerException(message: String?) : RuntimeException(message) {
    public constructor() : this(null)
}

public open class ClassCastException(message: String?) : RuntimeException(message) {
    public constructor() : this(null)
}

public open class NoSuchElementException(message: String?) : RuntimeException(message) {
    public constructor() : this(null)
}

public open class ArithmeticException(message: String?) : RuntimeException(message) {
    public constructor() : this(null)
}

public open class NoWhenBranchMatchedException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class UninitializedPropertyAccessException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class UnsupportedOperationException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

public open class AssertionError(message: String?, cause: Throwable?) : Error(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(message: Any?) : this(message?.toString(), message as? Throwable)
}

public open class OutOfMemoryError(message: String?) : Error(message) {
    public constructor() : this(null)
}

public open class ConcurrentModificationException(message: String?, cause: Throwable?) : RuntimeException(message, cause) {
    public constructor() : this(null, null)
    public constructor(message: String?) : this(message, null)
    public constructor(cause: Throwable?) : this(cause?.toString(), cause)
}

// Match the internal errors used by the common non-JVM initialization helper.
internal class ExceptionInInitializerError(cause: Throwable?) : Error(null, cause)
internal class NoClassDefFoundError(message: String?) : Error(message)

/**
 * Thrown after invocation of a function or property that was expected to return `Nothing`, but returned something instead.
 */
@SinceKotlin("1.4")
@PublishedApi
internal class KotlinNothingValueException : RuntimeException {
    public constructor() : super()
    public constructor(message: String?) : super(message)
    public constructor(message: String?, cause: Throwable?) : super(message, cause)
    public constructor(cause: Throwable?) : super(cause)
}
