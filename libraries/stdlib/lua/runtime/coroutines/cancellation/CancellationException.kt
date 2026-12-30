/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.coroutines.cancellation

// The common metadata exposes the cause-taking overloads as factories.
// Keep their signatures distinct from the constructor seen by the Lua frontend.
@SinceKotlin("1.4")
public actual open class CancellationException internal constructor(cause: Throwable?, message: String?) :
    IllegalStateException(message, cause) {
    public actual constructor() : this(null, null)
    public actual constructor(message: String?) : this(null, message)
}

@SinceKotlin("1.4")
public actual fun CancellationException(message: String?, cause: Throwable?): CancellationException =
    CancellationException(cause, message)

@SinceKotlin("1.4")
public actual fun CancellationException(cause: Throwable?): CancellationException =
    CancellationException(cause, cause?.toString())
