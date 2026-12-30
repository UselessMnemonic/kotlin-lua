/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin

/** The base class for all errors and exceptions. */
public actual open class Throwable public actual constructor(
    public actual open val message: String?,
    public actual open val cause: Throwable?,
) {
    internal var suppressedExceptionsList: MutableList<Throwable>? = null

    public actual constructor(message: String?) : this(message, null)
    public actual constructor(cause: Throwable?) : this(cause?.toString(), cause)
    public actual constructor() : this(null, null)
}
