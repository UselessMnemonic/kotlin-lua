/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.lua.config

import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName

/** Native classifiers provided by libraries. Recognition does not require resolving absent declarations. */
enum class LuaNativeType(className: String, val tag: String) {
    FUNCTION("LuaFunction", "function"),
    STRING("LuaString", "string"),
    TABLE("LuaTable", "table"),
    THREAD("LuaThread", "thread"),
    VECTOR("LuauVector", "vector"),
    BUFFER("LuauBuffer", "buffer");

    val classId: ClassId = ClassId.topLevel(FqName("kotlin.lua.$className"))

    companion object {
        private val byClassId = entries.associateBy { it.classId }

        fun fromClassId(classId: ClassId?): LuaNativeType? = byClassId[classId]
    }
}
