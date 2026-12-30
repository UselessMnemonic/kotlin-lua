/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.lua.internal

import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.internal.UsedFromCompilerGeneratedCode

@PublishedApi
@UsedFromCompilerGeneratedCode
internal fun <T> getContinuation(): Continuation<T> = throw NotImplementedError("Implemented as intrinsic")

@PublishedApi
@UsedFromCompilerGeneratedCode
internal inline suspend fun getCoroutineContext(): CoroutineContext = getContinuation<Any?>().context

@PublishedApi
@UsedFromCompilerGeneratedCode
internal inline suspend fun <T> suspendCoroutineUninterceptedOrReturn(block: (Continuation<T>) -> Any?): T =
    returnIfSuspended<T>(block(getContinuation<T>()))

@PublishedApi
@UsedFromCompilerGeneratedCode
@Suppress("UNCHECKED_CAST")
internal suspend fun <T> returnIfSuspended(argument: Any?): T = argument as T

@PublishedApi
internal fun coroutineSuspended(): Any = COROUTINE_SUSPENDED

@PublishedApi
internal fun coroutineResult(result: Result<Any?>): Any? = result.getOrThrow()

@PublishedApi
internal fun coroutineFrame(
    completion: Continuation<Any?>,
    resume: (Result<Any?>) -> Any?
): Continuation<Any?> = CoroutineFrame(completion, resume)

@PublishedApi
internal fun releaseCoroutineFrame(frame: Continuation<Any?>) {
    (frame as CoroutineFrame).releaseIntercepted()
}

// Initial calls return or throw directly. Only a suspended frame owns a later completion.
@PublishedApi
internal fun startCoroutineFrame(frame: Continuation<Any?>, resume: (Result<Any?>?) -> Any?): Any? {
    var suspended = false
    try {
        val outcome = resume(null)
        suspended = outcome === COROUTINE_SUSPENDED
        return outcome
    } finally {
        if (!suspended) releaseCoroutineFrame(frame)
    }
}

internal class CoroutineFrame(
    private val completion: Continuation<Any?>,
    private val doResume: (Result<Any?>) -> Any?
) : Continuation<Any?> {
    override val context: CoroutineContext = completion.context
    private var cached: Continuation<Any?>? = null
    private var completed = false

    fun intercepted(): Continuation<Any?> {
        check(!completed)
        val existing = cached
        if (existing != null) return existing
        val wrapper = context[ContinuationInterceptor]?.interceptContinuation(this) ?: this
        cached = wrapper
        return wrapper
    }

    fun releaseIntercepted() {
        val wrapper = cached
        cached = null
        completed = true
        if (wrapper != null && wrapper !== this) {
            context[ContinuationInterceptor]!!.releaseInterceptedContinuation(wrapper)
        }
    }

    override fun resumeWith(result: Result<Any?>) {
        // Resume consecutive compiler frames without growing the Lua stack.
        var current = this
        var input = result
        while (true) {
            check(!current.completed)
            try {
                val outcome = current.doResume(input)
                if (outcome === COROUTINE_SUSPENDED) return
                input = Result.success(outcome)
            } catch (failure: dynamic) {
                // Like Kotlin/JS, forward the native payload without wrapping it.
                // Result.Failure retains the status even when the payload is nil.
                input = Result.failure(failure)
            }
            current.releaseIntercepted()
            val next = current.completion
            if (next !is CoroutineFrame) {
                // Match Kotlin/JS CoroutineImpl at public completion. Its nullable exception
                // slot turns an escaping native nil into a successful null. Keep the failure
                // tagged until here so suspended Kotlin handlers still receive it.
                if (input.isFailure && input.exceptionOrNull() == null) next.resumeWith(Result.success(null))
                else next.resumeWith(input)
                return
            }
            current = next
        }
    }
}
