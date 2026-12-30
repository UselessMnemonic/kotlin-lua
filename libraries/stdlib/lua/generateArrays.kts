/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

import templates.*
import java.io.File

// Use the common implementations until Lua can compile all of _Arrays.kt.
val templates = with(Aggregates) {
    listOf(f_all, f_any_predicate, f_count_predicate, f_fold, f_forEach, f_forEachIndexed, Elements.f_getOrElse, Elements.f_getOrNull, SequenceOps.f_asSequence)
}
val queries = with(Elements) {
    listOf(
        ArrayOps.f_isEmpty, ArrayOps.f_isNotEmpty, ArrayOps.f_indices, ArrayOps.f_lastIndex,
        Aggregates.f_any, Aggregates.f_none, Aggregates.f_none_predicate, Aggregates.f_count,
        f_contains, f_indexOf, f_lastIndexOf, f_indexOfFirst, f_indexOfLast,
        f_elementAt, f_elementAtOrElse, f_elementAtOrNull,
        f_first, f_firstOrNull, f_first_predicate, f_firstOrNull_predicate, f_find,
        f_last, f_lastOrNull, f_last_predicate, f_lastOrNull_predicate, f_findLast,
        f_single, f_singleOrNull, f_single_predicate, f_singleOrNull_predicate,
        f_firstNotNullOf, f_firstNotNullOfOrNull,
        f_random, f_random_random, f_randomOrNull, f_randomOrNull_random,
    ) + f_components
}
val arraySums = Aggregates.f_sumOf()
val transformations = with(Aggregates) {
    listOf(
        Numeric.f_sum, Numeric.f_average, *arraySums.toTypedArray(),
        Aggregates.f_sumBy, Aggregates.f_sumByDouble,
        Ordering.f_shuffle, Ordering.f_shuffleRandom,
        Ordering.f_sortBy, Ordering.f_sortByDescending, Ordering.f_sortDescending, ArrayOps.f_sortDescending_range,
        Ordering.f_sorted, Ordering.f_sortedBy, Ordering.f_sortedByDescending, Ordering.f_sortedDescending, Ordering.f_sortedWith,
        Ordering.f_sortedArray, Ordering.f_sortedArrayDescending, Ordering.f_sortedArrayWith,
        Ordering.f_reverse, Ordering.f_reverse_range, Ordering.f_reversed, Ordering.f_reversedArray,
        StringJoinOps.f_joinTo, StringJoinOps.f_joinToString,
        Filtering.f_drop, Filtering.f_dropLast, Filtering.f_dropWhile, Filtering.f_dropLastWhile,
        Filtering.f_take, Filtering.f_takeLast, Filtering.f_takeWhile, Filtering.f_takeLastWhile,
        Filtering.f_filter, Filtering.f_filterTo, Filtering.f_filterIndexed, Filtering.f_filterIndexedTo,
        Filtering.f_filterNot, Filtering.f_filterNotTo, Filtering.f_filterNotNull, Filtering.f_filterNotNullTo,
        Filtering.f_filterIsInstance, Filtering.f_filterIsInstanceTo, Guards.f_requireNoNulls, SequenceOps.f_asIterable,
        Mapping.f_flatMap, Mapping.f_flatMapSequence, Mapping.f_flatMapTo, Mapping.f_flatMapToSequence,
        *Mapping.f_flatMapIndexed.toTypedArray(), *Mapping.f_flatMapIndexedTo.toTypedArray(),
        Snapshots.f_associate, Snapshots.f_associateBy_key, Snapshots.f_associateBy_key_value,
        Snapshots.f_associateByTo_key, Snapshots.f_associateByTo_key_value, Snapshots.f_associateTo,
        Snapshots.f_associateWith, Snapshots.f_associateWithTo,
        Snapshots.f_toCollection, Snapshots.f_toHashSet, Snapshots.f_toList, Snapshots.f_toMutableList, Snapshots.f_toSet,
        SetOps.f_distinct, SetOps.f_distinctBy, SetOps.f_intersect, SetOps.f_subtract, SetOps.f_toMutableSet, SetOps.f_union,
        Mapping.f_groupBy_key, Mapping.f_groupBy_key_value, Mapping.f_groupByTo_key, Mapping.f_groupByTo_key_value,
        Mapping.f_groupingBy,
        Mapping.f_map, Mapping.f_mapTo, Mapping.f_mapIndexed, Mapping.f_mapIndexedTo,
        Mapping.f_mapNotNull, Mapping.f_mapNotNullTo, Mapping.f_mapIndexedNotNull, Mapping.f_mapIndexedNotNullTo,
        Mapping.f_withIndex,
        Generators.f_partition, Generators.f_zip, Generators.f_zip_transform, Generators.f_zip_array,
        Generators.f_zip_array_transform, Generators.f_zip_sameArray, Generators.f_zip_sameArray_transform,
        f_foldIndexed, f_foldRight, f_foldRightIndexed,
        f_runningFold, f_runningFoldIndexed, f_scan, f_scanIndexed,
        f_runningReduce, f_runningReduceIndexed, f_runningReduceSuper, f_runningReduceIndexedSuper,
        f_onEach, f_onEachIndexed,
        f_allDistinct, f_allDistinctBy, f_allEqual, f_allEqualBy,
        Ordering.f_isSorted, Ordering.f_isSortedBy, Ordering.f_isSortedByDescending, Ordering.f_isSortedDescending, Ordering.f_isSortedWith,
        f_reduce, f_reduceSuper, f_reduceOrNull, f_reduceOrNullSuper,
        f_reduceIndexed, f_reduceIndexedSuper, f_reduceIndexedOrNull, f_reduceIndexedOrNullSuper,
        f_reduceRight, f_reduceRightSuper, f_reduceRightOrNull, f_reduceRightOrNullSuper,
        f_reduceRightIndexed, f_reduceRightIndexedSuper, f_reduceRightIndexedOrNull, f_reduceRightIndexedOrNullSuper,
    ) + f_minMax + f_minMaxBy + f_minMaxWith + f_minMaxOf() + f_minMaxOfWith()
}
// Kotlin/Lua unsigned arrays have their own storage. Use the indexed primitive bodies
// for operations that delegate to the signed storage field on other platforms.
val indexedQueries = setOf(
    Ordering.f_reverse, Ordering.f_reverse_range, Ordering.f_reversedArray,
    Filtering.f_sliceArray, Filtering.f_sliceArrayRange,
    ArrayOps.f_indices, ArrayOps.f_lastIndex, Aggregates.f_any, Elements.f_indexOf, Elements.f_lastIndexOf,
    Elements.f_indexOfFirst, Elements.f_indexOfLast, Elements.f_first, Elements.f_last, Elements.f_single,
)
val slices = listOf(Filtering.f_slice, Filtering.f_slice_range, Filtering.f_sliceArray, Filtering.f_sliceArrayRange)
val invariantOperations = setOf(
    Ordering.f_sortedArray, Ordering.f_sortedArrayDescending,
    Ordering.f_shuffle, Ordering.f_shuffleRandom, Ordering.f_reverse, Ordering.f_reverse_range, Ordering.f_reversedArray,
    Filtering.f_sliceArray, Filtering.f_sliceArrayRange, Guards.f_requireNoNulls,
)
// Base64, SlidingWindow and ArrayDeque must resolve array operations in the common source set.
val headers = StringBuilder().apply {
    appendLine(COPYRIGHT_NOTICE)
    appendLine("package kotlin.collections")
    appendLine()
    appendLine(autoGeneratedWarning("generateArrays.kts"))
    appendLine()
}
val source = buildString {
    appendLine(COPYRIGHT_NOTICE)
    appendLine("@file:OptIn(kotlin.contracts.ExperimentalContracts::class)")
    appendLine("package kotlin.collections")
    appendLine()
    appendLine("import kotlin.contracts.*")
    appendLine("import kotlin.random.Random")
    appendLine()
    appendLine(autoGeneratedWarning("generateArrays.kts"))
    appendLine()
    for (template in templates + queries + transformations + slices) {
        val members = template.instantiate(listOf(KotlinTarget.Common)).toList()
        for (common in members) {
            // Like Wasm, elementAt must check bounds even when raw get is unchecked.
            val member = if (template == Elements.f_elementAt) {
                MemberBuilder(common.allowedPlatforms, common.target, common.family, primitive = common.primitive).apply {
                    keyword = common.keyword
                    signature = common.signature
                    doc { common.doc!! }
                    common.since?.let { since(it) }
                    returns("T")
                    inlineOnly()
                    body { """return elementAtOrElse(index) { throw IndexOutOfBoundsException("index: ${'$'}index, size: ${'$'}size") }""" }
                }
            } else common
            if (template == SequenceOps.f_asSequence && member.family == Family.ArraysOfUnsigned) continue
            when (member.family) {
                Family.ArraysOfObjects, Family.ArraysOfPrimitives -> Unit
                Family.InvariantArraysOfObjects -> if (template !in invariantOperations) continue
                Family.ArraysOfUnsigned -> member.annotation("@ExperimentalUnsignedTypes")
                else -> continue
            }
            when (template) {
                SequenceOps.f_asSequence -> member.body {
                    """
                    if (size == 0) return emptySequence()
                    return Sequence { this.iterator() }
                    """
                }
                in Elements.f_components, Filtering.f_slice -> {
                    // These library operations check bounds independently of raw array access.
                    val body = requireNotNull(member.body).replace("get(", "elementAt(")
                    member.body { body }
                }
                in indexedQueries -> if (member.family == Family.ArraysOfUnsigned) {
                    val signed = members.single {
                        it.family == Family.ArraysOfPrimitives && it.primitive?.name == member.primitive!!.name.removePrefix("U")
                    }
                    member.body { requireNotNull(signed.body) }
                    // The indexed range body calls the internal range validator.
                    if (template == Ordering.f_reverse_range) member.inline(Inline.No)
                    // Preserve the getter call for the same loop recognition as signed arrays.
                    if (template == ArrayOps.f_indices) member.inline(Inline.No)
                }
                in queries, in transformations, Elements.f_getOrNull, Filtering.f_slice_range -> Unit
                else -> member.inline()
            }
            if (template == Filtering.f_sliceArray) {
                var body = requireNotNull(member.body).replace("this[sourceIndex]", "elementAt(sourceIndex)")
                if (member.family == Family.InvariantArraysOfObjects) {
                    member.suppress("UNCHECKED_CAST")
                    body = body.replace("arrayOfNulls(this, indices.size)", "arrayOfNulls<Any?>(indices.size) as Array<T>")
                }
                member.body { body }
            }
            // Unsigned arrays declare isEmpty as a Collection member in common metadata.
            // Its signed-storage implementation is unavailable on Lua.
            if (member.family == Family.ArraysOfUnsigned && (template in queries || template in transformations)) {
                val body = requireNotNull(member.body).replace("isEmpty()", "(size == 0)")
                member.body { body }
            }
            // Keep reverse searches independent of reversed() on a KLIB-local indices getter.
            if (template in setOf(Elements.f_lastIndexOf, Elements.f_indexOfLast, Elements.f_last_predicate, Elements.f_lastOrNull_predicate)) {
                val body = requireNotNull(member.body).replace("indices.reversed()", "lastIndex downTo 0")
                member.body { body }
            }
            if (template == Numeric.f_sum && member.family == Family.ArraysOfUnsigned) {
                // Lua unsigned arrays do not expose signed storage.
                val selector = if (member.primitive!!.name == member.returns) "it" else "it.toUInt()"
                member.body { "return sumOf { $selector }" }
            }
            val commonQuery = member.family == Family.ArraysOfObjects &&
                    (template == ArrayOps.f_isEmpty || template == ArrayOps.f_lastIndex || template == ArrayOps.f_indices || template in arraySums)
            val byteJoin = member.primitive == PrimitiveType.Byte && (template == StringJoinOps.f_joinTo || template == StringJoinOps.f_joinToString)
            member.build(if (commonQuery || byteJoin) headers else this)
        }
    }

    // Keep the array live and let AbstractList perform erased element comparisons.
    for (common in ArrayOps.f_asList.instantiate(listOf(KotlinTarget.Common))) {
        if (common.family == Family.ArraysOfObjects) {
            common.build(headers)
            continue
        }
        with(MemberBuilder(common.allowedPlatforms, common.target, common.family, primitive = common.primitive)) {
            keyword = common.keyword
            signature = common.signature
            doc { requireNotNull(common.doc) }
            common.since?.let { since(it) }
            if (family == Family.ArraysOfUnsigned) annotation("@ExperimentalUnsignedTypes")
            returns("List<T>")
            body {
                """
                return object : AbstractList<T>(), RandomAccess {
                    override val size: Int get() = this@asList.size
                    override fun get(index: Int): T = this@asList.elementAt(index)
                }
                """
            }
            build(this@buildString)
        }
    }

    // The common array implementation recursively calls these operations.
    val deepOperations = with(ArrayOps) {
        listOf(
            f_contentDeepEquals, f_contentDeepEquals_nullable,
            f_contentDeepHashCode, f_contentDeepHashCode_nullable,
            f_contentDeepToString, f_contentDeepToString_nullable,
        )
    }
    for (template in deepOperations) {
        for (member in template.instantiate(listOf(KotlinTarget.Common, KotlinTarget.WASM))) {
            member.build(if (member.target == KotlinTarget.Common) headers else this)
        }
    }

    // Reuse the Native/Wasm shallow content operations and nullable signatures.
    val contentOperations = with(ArrayOps) { listOf(f_contentEquals_nullable, f_contentHashCode_nullable, f_contentToString_nullable) }
    for (template in contentOperations) {
        val implementations = template.instantiate(listOf(KotlinTarget.WASM)).associateBy { it.primitive }
        for (common in template.instantiate(listOf(KotlinTarget.Common))) {
            for (target in listOf(KotlinTarget.Common, KotlinTarget.WASM)) {
                with(MemberBuilder(common.allowedPlatforms, target, common.family, primitive = common.primitive)) {
                    keyword = common.keyword
                    signature = common.signature
                    doc { requireNotNull(common.doc) }
                    samples = common.samples
                    common.since?.let { since(it) }
                    infix(common.infix)
                    receiver("SELF?")
                    returns(requireNotNull(common.returns))
                    if (family == Family.ArraysOfUnsigned) annotation("@ExperimentalUnsignedTypes")
                    on(Platform.Native) {
                        if (family == Family.ArraysOfUnsigned) {
                            // Lua exposes signed storage through a view. Only display uses unsigned values.
                            val unsigned = primitive!!.name
                            val signed = unsigned.removePrefix("U")
                            body {
                                if (template == ArrayOps.f_contentToString_nullable) {
                                    """return this?.as${signed}Array()?.joinToString(", ", "[", "]") { it.to$unsigned().toString() } ?: "null""""
                                } else {
                                    requireNotNull(common.body).replace(".storage", ".as${signed}Array()")
                                }
                            }
                        } else {
                            body { requireNotNull(implementations.getValue(primitive).body) }
                        }
                    }
                    build(if (target == KotlinTarget.Common) headers else this@buildString)
                }
            }
        }
    }

    appendLine("""
        private fun checkArrayRange(fromIndex: Int, toIndex: Int, size: Int) {
            if (fromIndex < 0 || toIndex > size) throw IndexOutOfBoundsException()
            if (fromIndex > toIndex) throw IllegalArgumentException()
        }

        // All KArray kinds store elements at one-based keys, including holes for null.
        private fun copyArrayRange(source: dynamic, destination: dynamic, destinationOffset: Int, startIndex: Int, endIndex: Int) {
            if (startIndex == endIndex) return
            moveArrayElements(arrayStorage(source), startIndex + 1, endIndex, destinationOffset + 1, arrayStorage(destination))
        }

        internal fun moveArrayElements(source: dynamic, first: Int, last: Int, target: Int, destination: dynamic) {
            if (target > first) {
                var i = last - first
                while (i >= 0) {
                    destination[target + i] = source[first + i]
                    i--
                }
            } else {
                var i = 0
                while (i <= last - first) {
                    destination[target + i] = source[first + i]
                    i++
                }
            }
        }
    """.trimIndent())
    appendLine()

    with(ArrayOps) {
        for (member in f_toPrimitiveArray.instantiate(listOf(KotlinTarget.Common))) {
            if (member.family == Family.ArraysOfObjects && member.primitive!!.isUnsigned()) {
                // Unsigned array initializer factories are unavailable on Lua.
                member.body {
                    """
                    val result = ${member.returns}(size)
                    for (index in 0 until size) result[index] = this[index]
                    return result
                    """
                }
            }
            member.build(this@buildString)
        }

        // Use Native's indexed copies for both signed and unsigned Lua arrays.
        for (template in listOf(f_plusElement.last(), f_plus.last(), f_plus_collection.last(), f_plus_array.last())) {
            val members = template.instantiate(listOf(KotlinTarget.Common, KotlinTarget.Native))
                .filter { it.target == KotlinTarget.Native || it.family == Family.ArraysOfUnsigned }.toList()
            for (native in members) {
                with(MemberBuilder(native.allowedPlatforms, KotlinTarget.Common, native.family, primitive = native.primitive)) {
                    keyword = native.keyword
                    signature = native.signature
                    operator(native.operator)
                    doc { requireNotNull(native.doc) }
                    returns(requireNotNull(native.returns))
                    if (template == f_plusElement.last()) inlineOnly()
                    val implementation = if (family == Family.ArraysOfUnsigned) {
                        annotation("@ExperimentalUnsignedTypes")
                        members.single {
                            it.family == Family.ArraysOfPrimitives && it.primitive?.name == primitive!!.name.removePrefix("U")
                        }
                    } else native
                    body {
                        val code = requireNotNull(implementation.body)
                        if (family == Family.InvariantArraysOfObjects) code else code.replace("copyOfUninitializedElements(", "copyOf(")
                    }
                    build(this@buildString)
                }
            }
        }

        for (template in listOf(f_asSignedArray, f_asUnsignedArray)) {
            for (member in template.instantiate(listOf(KotlinTarget.Common))) {
                val unsigned = member.primitive!!.name
                val target = if (template == f_asSignedArray) unsigned.removePrefix("U") else unsigned
                val metatable = target.replaceFirstChar { it.lowercaseChar() } + "ArrayMetatable"
                member.annotation("@ExperimentalUnsignedTypes")
                member.body { "return arrayView(this, $metatable)" }
                member.build(this@buildString)
            }
        }

        // Lua stores unsigned elements directly, so a copy must convert each element.
        for (template in listOf(f_toSignedArray, f_toUnsignedArray)) {
            for (member in template.instantiate(listOf(KotlinTarget.Common))) {
                val unsigned = member.primitive!!.name
                val target = if (template == f_toSignedArray) unsigned.removePrefix("U") else unsigned
                member.annotation("@ExperimentalUnsignedTypes")
                member.body {
                    """
                    val result = ${target}Array(size)
                    for (i in 0 until size) result[i] = this[i].to$target()
                    return result
                    """
                }
                member.build(this@buildString)
            }
        }

        // Native/Wasm supply the stable object sort and primitive sorts. Unsigned sorting is common.
        for (template in listOf(f_toTypedArray, f_sort, f_sortWith, f_sort_range, f_sortWith_range)) {
            val members = template.instantiate(listOf(KotlinTarget.Common, KotlinTarget.Native))
                .filter { it.target == KotlinTarget.Native || it.family == Family.ArraysOfUnsigned }
            for (member in members) {
                with(MemberBuilder(member.allowedPlatforms, KotlinTarget.Common, member.family, primitive = member.primitive)) {
                    keyword = member.keyword
                    signature = member.signature
                    doc { requireNotNull(member.doc) }
                    member.since?.let { since(it) }
                    typeParams += member.typeParams
                    if (family == Family.ArraysOfUnsigned) annotation("@ExperimentalUnsignedTypes")
                    returns(requireNotNull(member.returns))
                    body { requireNotNull(member.body) }
                    build(this@buildString)
                }
            }
        }
        for (template in listOf(f_copyInto, f_fill, f_copyOf.last(), f_copyOf_newSize.last(), f_copyOfRange.last())) {
            for (common in template.instantiate(listOf(KotlinTarget.Common))) {
                // Use the common signature and documentation with a Lua implementation.
                with(MemberBuilder(common.allowedPlatforms, common.target, common.family, primitive = common.primitive)) {
                    keyword = common.keyword
                    signature = common.signature
                    doc { common.doc!! }
                    common.since?.let { since(it) }
                    if (family == Family.ArraysOfUnsigned) annotation("@ExperimentalUnsignedTypes")
                    val objects = family == Family.InvariantArraysOfObjects
                    val resize = template == f_copyOf_newSize.last()
                    val copyInto = objects && template == f_copyInto
                    if (common.hasPlatformSpecializations && (template == f_fill || copyInto || (objects && resize))) {
                        common.build(headers)
                        explicitActual()
                        if (template == f_fill || copyInto) suppress("ACTUAL_FUNCTION_WITH_DEFAULT_ARGUMENTS")
                    }
                    returns(when {
                        template == f_fill -> "Unit"
                        objects && resize -> "Array<T?>"
                        else -> "SELF"
                    })
                    fun allocate(size: String): String {
                        if (!objects) return "SELF($size)"
                        suppress("UNCHECKED_CAST")
                        return "arrayOfNulls<Any?>($size) as Array<${if (resize) "T?" else "T"}>"
                    }
                    when (template) {
                        f_copyInto -> {
                            if (objects) receiver("Array<out T>")
                            annotation("@IgnorableReturnValue")
                            body {
                                """
                                checkArrayRange(startIndex, endIndex, size)
                                if (destinationOffset < 0 || destinationOffset > destination.size - (endIndex - startIndex))
                                    throw IndexOutOfBoundsException()
                                copyArrayRange(this, destination, destinationOffset, startIndex, endIndex)
                                return destination
                                """
                            }
                        }
                        f_fill -> body {
                            """
                            checkArrayRange(fromIndex, toIndex, size)
                            for (i in fromIndex until toIndex) this[i] = element
                            """
                        }
                        f_copyOf.last() -> body { "return copyOfRange(0, size)" }
                        f_copyOf_newSize.last() -> body {
                            """
                            if (newSize < 0) throw IllegalArgumentException()
                            val result = ${allocate("newSize")}
                            copyArrayRange(this, result, 0, 0, if (newSize < size) newSize else size)
                            return result
                            """
                        }
                        f_copyOfRange.last() -> body {
                            """
                            checkArrayRange(fromIndex, toIndex, size)
                            val result = ${allocate("toIndex - fromIndex")}
                            copyArrayRange(this, result, 0, fromIndex, toIndex)
                            return result
                            """
                        }
                    }
                    build(this@buildString)
                }
            }
        }
    }
}
// Numeric templates emit JVM overload names even for the common target.
// Optional JVM expectations are unavailable in Lua platform sources.
File(args[1]).writeText(headers.toString().trimEnd().lines()
    .joinToString("\n", postfix = "\n") { it.trimEnd() })
File(args[0]).writeText(source.trimEnd().lines()
    .filterNot { it.startsWith("@kotlin.jvm.JvmName(") }
    .joinToString("\n", postfix = "\n") { it.trimEnd() })
