/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.reflect

internal class KClassImpl<T : Any>(
    override val simpleName: String?,
    private val predicate: (Any?) -> Boolean,
    val associatedObject: ((KClass<*>) -> Any?)?,
) : KClass<T> {
    override val qualifiedName: String?
        get() = null

    override fun isInstance(value: Any?): Boolean = value != null && predicate(value)

    // The compiler caches a single instance for each classifier in a linked program.
    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = simpleName?.hashCode() ?: 0

    override fun toString(): String = "class ${simpleName ?: "<anonymous>"}"
}
