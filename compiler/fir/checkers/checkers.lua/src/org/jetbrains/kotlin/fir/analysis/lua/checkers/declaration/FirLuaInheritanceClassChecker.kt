/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.fir.analysis.lua.checkers.declaration

import org.jetbrains.kotlin.builtins.functions.FunctionTypeKind
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.diagnostics.DiagnosticReporter
import org.jetbrains.kotlin.diagnostics.reportOn
import org.jetbrains.kotlin.fir.analysis.checkers.MppCheckerKind
import org.jetbrains.kotlin.fir.analysis.checkers.context.CheckerContext
import org.jetbrains.kotlin.fir.analysis.checkers.declaration.FirClassChecker
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.fir.declarations.FirClass
import org.jetbrains.kotlin.fir.declarations.utils.isExternal
import org.jetbrains.kotlin.fir.declarations.utils.superConeTypes
import org.jetbrains.kotlin.fir.resolve.fullyExpandedType
import org.jetbrains.kotlin.fir.resolve.lookupSuperTypes
import org.jetbrains.kotlin.fir.types.classId
import org.jetbrains.kotlin.fir.types.functionTypeKind
import org.jetbrains.kotlin.lua.config.LuaNativeType
import org.jetbrains.kotlin.name.StandardClassIds

internal object FirLuaInheritanceClassChecker : FirClassChecker(MppCheckerKind.Platform) {

    context(context: CheckerContext, reporter: DiagnosticReporter)
    override fun check(declaration: FirClass) {
        val session = context.session
        if (declaration.isExternal && declaration.classKind != ClassKind.INTERFACE && declaration.classKind != ClassKind.OBJECT) {
            reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "External classes are not supported in Kotlin/Lua.")
            return
        }
        if (LuaNativeType.fromClassId(declaration.symbol.classId) != null) return
        // The stdlib KFunction marker itself must extend Function for callable references.
        if (declaration.symbol.classId != StandardClassIds.KFunction &&
            declaration.superConeTypes.any { it.fullyExpandedType().classId == StandardClassIds.Function }
        ) {
            reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "Inheriting the Function marker directly is prohibited in Kotlin/Lua.")
            return
        }

        // A diamond may inherit the same signature through different generic interfaces.
        val supertypes = lookupSuperTypes(declaration, lookupInterfaces = true, deep = true, session, substituteTypes = true)
        val native = supertypes.firstOrNull { LuaNativeType.fromClassId(it.classId) != null }
        val signatures = supertypes.filter { it.functionTypeKind(session) == FunctionTypeKind.Function }.toSet()
        when {
            native != null ->
                reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "Inheriting ${native.lookupTag.classId.shortClassName} is prohibited in Kotlin/Lua.")
            signatures.size > 1 ->
                reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "Implementing multiple function signatures is prohibited in Kotlin/Lua.")
            supertypes.any { it.functionTypeKind(session) == FunctionTypeKind.SuspendFunction } ->
                reporter.reportOn(declaration.source, FirErrors.UNSUPPORTED, "Implementing a suspend function type is not supported in Kotlin/Lua.")
        }
    }
}
