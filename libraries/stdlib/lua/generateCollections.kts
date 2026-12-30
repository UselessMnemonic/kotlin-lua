/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

import templates.*
import java.io.File

// Use the common implementations until Lua can compile all of _Collections.kt.
val plusOperations = with(Generators) { listOf(f_plus, f_plus_array, f_plus_iterable, f_plus_sequence, f_plusElement) }
val minusOperations = with(Generators) { listOf(f_minus, f_minus_array, f_minus_iterable, f_minus_sequence, f_minusElement) }
val templates = mapOf(
    Family.Maps to listOf(
        Elements.f_firstNotNullOf, Elements.f_firstNotNullOfOrNull, Snapshots.f_toList,
        Mapping.f_flatMap, Mapping.f_flatMapSequence, Mapping.f_flatMapTo, Mapping.f_flatMapToSequence,
        Mapping.f_map, Mapping.f_mapNotNull, Mapping.f_mapNotNullTo, Mapping.f_mapTo,
        Aggregates.f_all, Aggregates.f_any, Aggregates.f_any_predicate,
        Aggregates.f_count, Aggregates.f_count_predicate, Aggregates.f_forEach,
        Aggregates.f_none, Aggregates.f_none_predicate, Aggregates.f_onEach, Aggregates.f_onEachIndexed,
        SequenceOps.f_asIterable, SequenceOps.f_asSequence,
    ) + with(Aggregates) {
        f_minMaxBy + f_minMaxWith + f_minMaxOf() + f_minMaxOfWith()
    },
    Family.Sets to plusOperations + minusOperations,
    Family.Collections to listOf(
        Snapshots.f_toMutableList, Aggregates.f_count,
        Elements.f_random, Elements.f_random_random, Elements.f_randomOrNull, Elements.f_randomOrNull_random,
    ) + plusOperations,
    Family.Lists to listOf(
        Guards.f_requireNoNulls,
        Filtering.f_dropLast, Filtering.f_dropLastWhile, Filtering.f_takeLast, Filtering.f_takeLastWhile,
        Filtering.f_slice, Filtering.f_slice_range,
        Ordering.f_sortBy, Ordering.f_sortByDescending, Ordering.f_sortDescending,
        Ordering.f_shuffleRandom,
        Elements.f_elementAt, Elements.f_elementAtOrElse, Elements.f_elementAtOrNull,
        Elements.f_findLast, Elements.f_first, Elements.f_firstOrNull, Elements.f_getOrElse, Elements.f_getOrNull,
        Elements.f_indexOf, Elements.f_indexOfFirst, Elements.f_indexOfLast, Elements.f_lastIndexOf,
        Elements.f_last, Elements.f_last_predicate, Elements.f_lastOrNull, Elements.f_lastOrNull_predicate,
        Elements.f_single, Elements.f_singleOrNull,
        Aggregates.f_foldRight, Aggregates.f_foldRightIndexed,
        Aggregates.f_reduceRightSuper, Aggregates.f_reduceRightOrNullSuper,
        Aggregates.f_reduceRightIndexedSuper, Aggregates.f_reduceRightIndexedOrNullSuper,
    ) + Elements.f_components,
    Family.Iterables to listOf(
        Guards.f_requireNoNulls, Aggregates.f_onEach, Aggregates.f_onEachIndexed,
        Aggregates.f_allDistinct, Aggregates.f_allDistinctBy, Aggregates.f_allEqual, Aggregates.f_allEqualBy,
        Ordering.f_isSorted, Ordering.f_isSortedBy, Ordering.f_isSortedByDescending, Ordering.f_isSortedDescending, Ordering.f_isSortedWith,
        Ordering.f_sorted, Ordering.f_sortedDescending, Ordering.f_sortedWith, Ordering.f_sortedBy, Ordering.f_sortedByDescending,
        Ordering.f_reversed,
        Numeric.f_sum, Numeric.f_average, *Aggregates.f_sumOf().toTypedArray(),
        Aggregates.f_sumBy, Aggregates.f_sumByDouble,
        Elements.f_contains, Elements.f_elementAt, Elements.f_elementAtOrElse, Elements.f_elementAtOrNull,
        Elements.f_find, Elements.f_findLast, Elements.f_first, Elements.f_first_predicate,
        Elements.f_firstNotNullOf, Elements.f_firstNotNullOfOrNull, Elements.f_firstOrNull, Elements.f_firstOrNull_predicate,
        Elements.f_indexOf, Elements.f_indexOfFirst, Elements.f_indexOfLast, Elements.f_lastIndexOf,
        Elements.f_last, Elements.f_last_predicate, Elements.f_lastOrNull, Elements.f_lastOrNull_predicate,
        Elements.f_single, Elements.f_single_predicate, Elements.f_singleOrNull, Elements.f_singleOrNull_predicate,
        Filtering.f_drop, Filtering.f_dropWhile, Filtering.f_take, Filtering.f_takeWhile,
        Filtering.f_filterIsInstance, Filtering.f_filterIsInstanceTo,
        Filtering.f_filter, Filtering.f_filterTo, Filtering.f_filterIndexed, Filtering.f_filterIndexedTo,
        Filtering.f_filterNot, Filtering.f_filterNotTo, Filtering.f_filterNotNull, Filtering.f_filterNotNullTo,
        Snapshots.f_toCollection, Snapshots.f_toList, Snapshots.f_toMutableList,
        Snapshots.f_toHashSet, Snapshots.f_toSet,
        Snapshots.f_associate, Snapshots.f_associateTo, Snapshots.f_associateBy_key, Snapshots.f_associateByTo_key,
        Snapshots.f_associateBy_key_value, Snapshots.f_associateByTo_key_value, Snapshots.f_associateWith, Snapshots.f_associateWithTo,
        Mapping.f_groupBy_key, Mapping.f_groupByTo_key, Mapping.f_groupBy_key_value, Mapping.f_groupByTo_key_value,
        Mapping.f_groupingBy,
        Mapping.f_map, Mapping.f_mapTo, Mapping.f_mapIndexed, Mapping.f_mapIndexedTo,
        Mapping.f_mapNotNull, Mapping.f_mapNotNullTo, Mapping.f_mapIndexedNotNull, Mapping.f_mapIndexedNotNullTo,
        Mapping.f_withIndex,
        SetOps.f_distinct, SetOps.f_distinctBy, SetOps.f_intersect, SetOps.f_subtract, SetOps.f_toMutableSet, SetOps.f_union,
        Aggregates.f_all, Aggregates.f_any, Aggregates.f_any_predicate,
        Aggregates.f_count, Aggregates.f_count_predicate, Aggregates.f_none, Aggregates.f_none_predicate,
        Aggregates.f_fold, Aggregates.f_foldIndexed, Aggregates.f_forEach, Aggregates.f_forEachIndexed,
        Aggregates.f_reduceSuper, Aggregates.f_reduceOrNullSuper,
        Aggregates.f_reduceIndexedSuper, Aggregates.f_reduceIndexedOrNullSuper,
        Aggregates.f_runningFold, Aggregates.f_runningFoldIndexed, Aggregates.f_scan, Aggregates.f_scanIndexed,
        Aggregates.f_runningReduceSuper, Aggregates.f_runningReduceIndexedSuper,
        Generators.f_chunked, Generators.f_chunked_transform, Generators.f_windowed, Generators.f_windowed_transform,
        Generators.f_partition, Generators.f_zip, Generators.f_zip_transform, Generators.f_zip_array,
        Generators.f_zip_array_transform, Generators.f_zipWithNext, Generators.f_zipWithNext_transform,
        Mapping.f_flatMap, Mapping.f_flatMapSequence, Mapping.f_flatMapTo, Mapping.f_flatMapToSequence,
        *Mapping.f_flatMapIndexed.toTypedArray(), *Mapping.f_flatMapIndexedTo.toTypedArray(),
        StringJoinOps.f_joinTo, StringJoinOps.f_joinToString,
        SequenceOps.f_asIterable, SequenceOps.f_asSequence,
    ) + plusOperations + minusOperations + with(Aggregates) {
        f_minMax + f_minMaxBy + f_minMaxWith + f_minMaxOf() + f_minMaxOfWith()
    },
)
val source = buildString {
    appendLine(COPYRIGHT_NOTICE)
    appendLine("package kotlin.collections")
    appendLine()
    appendLine(autoGeneratedWarning("generateCollections.kts"))
    appendLine()
    appendLine("import kotlin.contracts.*")
    appendLine("import kotlin.random.Random")
    appendLine()
    for ((family, functions) in templates) {
        for (template in functions) {
            for (member in template.instantiate(listOf(KotlinTarget.Common))) {
                if (member.family != family) continue
                member.build(this)
            }
        }
    }
}
// Numeric templates emit JVM overload names even for the common target.
// Optional JVM expectations are unavailable in Lua platform sources.
File(args.single()).writeText(source.trimEnd().lines()
    .filterNot { it.startsWith("@kotlin.jvm.JvmName(") }
    .joinToString("\n", postfix = "\n") { it.trimEnd() })
