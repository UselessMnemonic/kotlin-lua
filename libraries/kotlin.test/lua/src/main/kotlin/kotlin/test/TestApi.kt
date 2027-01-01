/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

@file:Suppress("INVISIBLE_REFERENCE")

package kotlin.test

import kotlin.internal.UsedFromCompilerGeneratedCode
import kotlin.lua.LuaString
import kotlin.lua.decodeUtf8
import kotlin.lua.toUtf8

private var ignoredSuite = false
private var failures = 0
private var suiteName = ""
private val includes = mutableListOf<String>()
private val excludes = mutableListOf<String>()

@UsedFromCompilerGeneratedCode
internal fun configureTests(args: dynamic) {
    var index = 1
    while (true) {
        val bytes: LuaString = args[index++] ?: break
        val argument = bytes.decodeUtf8()
        when {
            argument.startsWith("--include=") -> includes.add(argument.substringAfter('='))
            argument.startsWith("--exclude=") -> excludes.add(argument.substringAfter('='))
        }
    }
}

// As in Kotlin/Native's Gradle filter, only '*' is special. Match the class or the full test name.
private fun selected(name: String): Boolean {
    if (includes.isEmpty() && excludes.isEmpty()) return true
    val fullName = "$suiteName.$name"
    val simpleClass = suiteName.substringAfterLast('.')
    fun matches(pattern: String): Boolean {
        if (pattern.matchesGlob(suiteName) || pattern.matchesGlob(fullName)) return true
        return pattern.isNotEmpty() && pattern[0].isUpperCase() &&
                (pattern.matchesGlob(simpleClass) || pattern.matchesGlob("$simpleClass.$name"))
    }
    return (includes.isEmpty() || includes.any { matches(it) }) && excludes.none { matches(it) }
}

// Lua has no common regex implementation. Retry from the last wildcard without recursion.
private fun String.matchesGlob(value: String): Boolean {
    var patternIndex = 0
    var valueIndex = 0
    var starIndex = -1
    var retry = 0
    while (valueIndex < value.length) {
        when {
            patternIndex < length && this[patternIndex] == '*' -> {
                starIndex = patternIndex++
                retry = valueIndex
            }
            patternIndex < length && this[patternIndex] == value[valueIndex] -> {
                patternIndex++
                valueIndex++
            }
            starIndex >= 0 -> {
                patternIndex = starIndex + 1
                valueIndex = ++retry
            }
            else -> return false
        }
    }
    while (patternIndex < length && this[patternIndex] == '*') patternIndex++
    return patternIndex == length
}

// Like the Wasm TeamCity adapter, report each test in an ignored suite without constructing its fixture.
@UsedFromCompilerGeneratedCode
internal fun suite(name: String, ignored: Boolean, block: () -> Unit) {
    val parentIgnored = ignoredSuite
    val parentName = suiteName
    val escaped = name.tcEscape()
    println("##teamcity[testSuiteStarted name='$escaped']")
    try {
        suiteName = if (parentName.isEmpty()) name else "$parentName.$name"
        ignoredSuite = parentIgnored || ignored
        block()
    } finally {
        suiteName = parentName
        ignoredSuite = parentIgnored
        println("##teamcity[testSuiteFinished name='$escaped']")
    }
}

@UsedFromCompilerGeneratedCode
internal fun test(name: String, ignored: Boolean, block: () -> Unit) {
    if (!selected(name)) return
    val escaped = name.tcEscape()
    if (ignoredSuite || ignored) {
        println("##teamcity[testIgnored name='$escaped']")
        return
    }

    println("##teamcity[testStarted name='$escaped']")
    try {
        block()
    } catch (failure: dynamic) {
        reportFailure(escaped, failure)
    } finally {
        println("##teamcity[testFinished name='$escaped']")
    }
}

private fun reportFailure(escapedName: String, failure: Any?) {
    failures++
    // A failing toString() or a native error with invalid UTF-8 must not abort the remaining tests.
    val description = try {
        val message = when (failure) {
            is Throwable -> failure.message ?: failure.toString()
            is LuaString -> failure.decodeUtf8()
            else -> failure.toString()
        }
        val details = if (failure is Throwable) failure.stackTraceToString() else message
        "message='${message.tcEscape()}' details='${details.tcEscape()}'"
    } catch (_: dynamic) {
        "message='Unable to render test failure'"
    }
    println("##teamcity[testFailed name='$escapedName' $description]")
}

@UsedFromCompilerGeneratedCode
internal fun finishTests() {
    if (failures != 0) {
        // The Lua 5.1 interpreter only prints string error payloads on exit.
        val summary: dynamic = "$failures test(s) failed".toUtf8()
        throw summary
    }
    println("OK")
}

private fun String.tcEscape(): String = replace("|", "||")
    .replace("'", "|'")
    .replace("\n", "|n")
    .replace("\r", "|r")
    .replace("\u0085", "|x")
    .replace("\u2028", "|l")
    .replace("\u2029", "|p")
    .replace("[", "|[")
    .replace("]", "|]")
