/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua

/** A native Luau vector, passed by value without a Kotlin wrapper. */
public interface LuauVector

/** A native Luau buffer. Casts preserve the underlying mutable storage. */
public interface LuauBuffer
