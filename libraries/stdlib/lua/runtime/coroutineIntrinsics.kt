/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.coroutines.intrinsics

import kotlin.coroutines.*
import kotlin.internal.InlineOnly
import kotlin.lua.internal.CoroutineFrame

// The lowered suspend function takes its continuation as the final argument.
@InlineOnly
public actual inline fun <T> (suspend () -> T).startCoroutineUninterceptedOrReturn(
    completion: Continuation<T>
): Any? {
    val block: dynamic = this
    val invoke: (Continuation<T>) -> Any? = block
    return invoke(interceptable(completion))
}

@InlineOnly
public actual inline fun <R, T> (suspend R.() -> T).startCoroutineUninterceptedOrReturn(
    receiver: R,
    completion: Continuation<T>
): Any? {
    val block: dynamic = this
    val invoke: (R, Continuation<T>) -> Any? = block
    return invoke(receiver, interceptable(completion))
}

@InlineOnly
internal actual inline fun <R, P, T> (suspend R.(P) -> T).startCoroutineUninterceptedOrReturn(
    receiver: R,
    param: P,
    completion: Continuation<T>
): Any? {
    val block: dynamic = this
    val invoke: (R, P, Continuation<T>) -> Any? = block
    return invoke(receiver, param, interceptable(completion))
}

// A tail call may suspend without creating its own frame. As on JS (KT-55869),
// give it an interceptable continuation without intercepting the initial call.
@PublishedApi
@Suppress("UNCHECKED_CAST")
internal fun <T> interceptable(completion: Continuation<T>): Continuation<T> =
    if (completion is CoroutineFrame) completion
    else CoroutineFrame(completion as Continuation<Any?>) { it.getOrThrow() }

public actual fun <T> (suspend () -> T).createCoroutineUnintercepted(
    completion: Continuation<T>
): Continuation<Unit> = starter(completion) { startCoroutineUninterceptedOrReturn(it) }

public actual fun <R, T> (suspend R.() -> T).createCoroutineUnintercepted(
    receiver: R,
    completion: Continuation<T>
): Continuation<Unit> = starter(completion) { startCoroutineUninterceptedOrReturn(receiver, it) }

@Suppress("UNCHECKED_CAST")
private fun <T> starter(completion: Continuation<T>, start: (Continuation<T>) -> Any?): Continuation<Unit> {
    var started = false
    lateinit var frame: CoroutineFrame
    frame = CoroutineFrame(completion as Continuation<Any?>) { input ->
        val value = input.getOrThrow()
        if (started) value else {
            started = true
            start(frame)
        }
    }
    return frame
}

public actual fun <T> Continuation<T>.intercepted(): Continuation<T> =
    if (this is CoroutineFrame) intercepted() else this
