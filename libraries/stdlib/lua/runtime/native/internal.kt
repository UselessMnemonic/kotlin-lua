/*
 * Copyright 2010-2021 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.native.internal

// The shared Native/Wasm HashMap uses KonanSet on its internal key and entry views.

internal interface KonanSet<out E> : Set<E> {
    fun getElement(element: @UnsafeVariance E): E?
}

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
internal annotation class CanBePrecreated
