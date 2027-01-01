/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

import kotlinx.collections.immutable.mutate
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList

fun main() {
    // Cross the 32-element vector boundary and modify a separate snapshot.
    val numbers = (0..64).toPersistentList()
    val edited = numbers.mutate {
        it[32] = -1
        it.removeAt(0)
    }
    check(numbers[32] == 32 && numbers.size == 65)
    check(edited[31] == -1 && edited.size == 64 && edited.last() == 64)

    val names = persistentSetOf("one", "two", "one")
    check(names.size == 2 && "one" in names && "one" !in names.remove("one"))

    val table = persistentMapOf("a" to 1, "b" to null)
    val updated = table.put("a", 7).remove("b")
    check(table["a"] == 1 && table.containsKey("b") && table["b"] == null)
    check(updated["a"] == 7 && !updated.containsKey("b"))
    println("OK")
}
