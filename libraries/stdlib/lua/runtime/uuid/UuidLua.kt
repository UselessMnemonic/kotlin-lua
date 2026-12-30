/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.uuid

// Neither PUC-Lua nor Luau has a standard source of cryptographically secure random bytes.
internal actual fun secureRandomBytes(destination: ByteArray): Unit =
    throw UnsupportedOperationException("No secure random source is available")
