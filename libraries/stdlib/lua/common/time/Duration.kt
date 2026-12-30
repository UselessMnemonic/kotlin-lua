/*
 * Copyright 2010-2025 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package kotlin.time

// Constants used by DurationUnit.kt until the full common Duration.kt can be included.
internal const val MAX_MILLIS = Long.MAX_VALUE / 2
internal const val MILLIS_IN_SECOND = 1000L
internal const val MILLIS_IN_MINUTE = MILLIS_IN_SECOND * 60L
internal const val MILLIS_IN_HOUR = MILLIS_IN_MINUTE * 60L
internal const val MILLIS_IN_DAY = MILLIS_IN_HOUR * 24L
