/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.binding
import com.github.michaelbull.result.get
import com.github.michaelbull.result.getError
import com.github.michaelbull.result.map

private fun double(input: Result<Int, String>): Result<Int, String> = input.map { it * 2 }

fun main() {
    check(double(Ok(21)).get() == 42)
    check(double(Err("bad")).getError() == "bad")

    val first: Result<Int, String> = Ok(10)
    val second: Result<Int, String> = Err("stop")
    var visited = 0
    val result = binding<Int, String> {
        val a = first.bind()
        visited++
        val b = second.bind()
        visited++
        a + b
    }
    check(visited == 1)
    check(result.getError() == "stop")
    println("OK")
}
