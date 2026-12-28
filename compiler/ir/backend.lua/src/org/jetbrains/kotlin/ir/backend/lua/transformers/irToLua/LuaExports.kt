/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.transformers.irToLua

import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.backend.lua.runtime.LuaBuiltIns
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrDeclarationWithName
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrProperty
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.jetbrains.kotlin.ir.util.file
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.ir.util.getAnnotation
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.util.isSimpleProperty
import org.jetbrains.kotlin.lua.ast.*
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.util.capitalizeDecapitalize.capitalizeAsciiOnly

internal val luaModule = ClassId.topLevel(FqName("kotlin.lua.LuaModule"))
internal val luaQualifier = ClassId.topLevel(FqName("kotlin.lua.LuaQualifier"))
internal val luaStatic = ClassId.topLevel(FqName("kotlin.lua.LuaStatic"))
internal val luaExport = ClassId.topLevel(FqName("kotlin.lua.LuaExport"))
internal val luaIgnore = luaExport.createNestedClassId(Name.identifier("Ignore"))
private val luaDefault = luaExport.createNestedClassId(Name.identifier("Default"))
internal val luaOverloads = ClassId.topLevel(FqName("kotlin.lua.LuaOverloads"))
internal val luaName = ClassId.topLevel(FqName("kotlin.lua.LuaName"))

internal fun IrDeclarationWithName.explicitLuaName(): String? {
    val annotation = getAnnotation(luaName.asSingleFqName()) ?: return null
    val argument = annotation.argumentMapping[Name.identifier("name")]
    return (argument as? IrConst)?.value as? String
        ?: throw LuaCodegenException("Expected a constant Lua name for '$fqNameWhenAvailable'.")
}

internal val IrProperty.publicSetter: IrSimpleFunction?
    get() = setter?.takeIf { it.visibility == DescriptorVisibilities.PUBLIC }

internal val IrProperty.usesFieldStorage: Boolean
    get() = isSimpleProperty && !isDelegated && backingField != null && overriddenSymbols.isEmpty()

internal fun IrProperty.luaAccessorNames(): Pair<String, String> {
    val name = name.asString()
    val prefixed = name.startsWith("is") && name.length > 2 && name[2] !in 'a'..'z'
    val suffix = if (prefixed) name.drop(2) else name.capitalizeAsciiOnly()
    return (if (prefixed) name else "get$suffix") to "set$suffix"
}

internal fun IrProperty.forEachLuaExport(bind: (String, IrDeclarationWithName) -> Unit) {
    val name = this.name.asString()
    val getter = requireNotNull(this.getter)
    val setter = this.publicSetter
    val fieldName = this.explicitLuaName()
    val getterName = getter.explicitLuaName()
    val setterName = setter?.explicitLuaName()
    if (usesFieldStorage) {
        if (getterName != null || setterName != null) {
            throw LuaCodegenException("Name the exported field '$name' on the property itself.")
        }
        bind(fieldName ?: name, this)
    } else {
        if (fieldName != null || setter != null && (getterName == null) != (setterName == null)) {
            throw LuaCodegenException("Name the exported accessors of '$name' together or use their default names.")
        }
        val [read, write] = luaAccessorNames()
        bind(getterName ?: read, getter)
        if (setter != null) bind(setterName ?: write, setter)
    }
}

internal sealed interface LuaExports {
    class Direct(val declaration: IrDeclarationWithName) : LuaExports
    class Named(val bindings: Map<String, IrDeclarationWithName>) : LuaExports
}

internal fun IrDeclarationWithName.isExported(): Boolean {
    if (hasAnnotation(luaIgnore)) return false
    if (this is IrClass && isCompanion) return visibility == DescriptorVisibilities.PUBLIC && (parent as IrClass).isExported()
    if (parent !is IrFile) return false
    if (hasAnnotation(luaExport) || hasAnnotation(luaDefault)) return true
    if (origin != IrDeclarationOrigin.DEFINED || !file.hasAnnotation(luaExport)) return false
    return when (this) {
        is IrClass -> visibility == DescriptorVisibilities.PUBLIC && !isExternal
        is IrSimpleFunction -> visibility == DescriptorVisibilities.PUBLIC && !isExternal
        is IrProperty -> visibility == DescriptorVisibilities.PUBLIC && !isExternal
        else -> false
    }
}

/** KL-027. Only the root module contributes public keys, regardless of output granularity. */
internal fun collectLuaExports(source: List<IrDeclaration>): LuaExports? {
    val selected = source.filterIsInstance<IrDeclarationWithName>().filter { it.isExported() }
    val direct = selected.firstOrNull { it.hasAnnotation(luaDefault) }
    if (direct != null) {
        val other = selected.firstOrNull { it !== direct }
        if (other != null) {
            throw LuaCodegenException("A direct Lua export '${direct.fqNameWhenAvailable}' conflicts with '${other.fqNameWhenAvailable}'.")
        }
        return LuaExports.Direct(direct)
    }
    if (selected.isEmpty()) return null
    val exports = mutableMapOf<String, IrDeclarationWithName>()
    fun bind(key: String, declaration: IrDeclarationWithName) {
        val previous = exports.put(key, declaration) ?: return
        throw LuaCodegenException("Duplicate Lua export '$key' for '${previous.fqNameWhenAvailable}' and '${declaration.fqNameWhenAvailable}'.")
    }
    for (declaration in selected) {
        when (declaration) {
            is IrClass, is IrSimpleFunction -> bind(declaration.explicitLuaName() ?: declaration.name.asString(), declaration)
            is IrProperty -> declaration.forEachLuaExport(::bind)
        }
    }
    return LuaExports.Named(exports)
}

internal fun generateLuaExports(
    exports: LuaExports,
    classes: LuaClassGenerator,
    implementation: (IrSimpleFunction) -> LuaName,
    defaultProvider: (IrValueParameter) -> LuaName,
): LuaBlock {
    if (exports is LuaExports.Direct) {
        val direct = exports.declaration
        if (direct is IrClass) {
            val value = if (direct.kind == ClassKind.OBJECT) classes.objectValue(direct.symbol) else classes.classValue(direct)
            return LuaBlock(emptyList(), LuaReturn(value))
        }
        require(direct is IrSimpleFunction)
        val function = implementation(direct)
        val adapter = exportAdapter(direct, function, defaultProvider)
            ?: return LuaBlock(emptyList(), LuaReturn(function))
        val name = LuaName("entry")
        val wrapper = LuaLocalFunction(name, adapter.parameters, adapter.body, isVararg = true)
        return LuaBlock(listOf(wrapper), LuaReturn(name))
    }
    require(exports is LuaExports.Named)
    val table = LuaName("exports")
    val bindings = mutableListOf<LuaStatement>(LuaLocalVariable(table, LuaEmptyTable))
    val reads = mutableListOf<LuaStatement>()
    val writes = mutableListOf<LuaStatement>()
    val key = LuaName("key")
    val value = LuaName("value")
    for ([name, declaration] in exports.bindings) {
        val literal = LuaStringLiteral(name.encodeToByteArray())
        when (declaration) {
            is IrClass -> {
                if (declaration.kind == ClassKind.OBJECT) {
                    val matches = LuaBinaryOperation(LuaBinaryOperator.EQ, key, literal)
                    reads += LuaIf(matches, LuaBlock(emptyList(), LuaReturn(classes.objectValue(declaration.symbol))))
                    val error = LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral("Read-only object '$name'".encodeToByteArray())))
                    writes += LuaIf(matches, LuaBlock(emptyList(), LuaReturn(error)))
                } else {
                    bindings += LuaIndexAssignment(LuaIndex(table, literal), classes.classValue(declaration))
                }
            }
            is IrSimpleFunction -> {
                val slot = LuaIndex(table, literal)
                val function = implementation(declaration)
                val adapter = exportAdapter(declaration, function, defaultProvider)
                bindings += if (adapter == null) LuaIndexAssignment(slot, function)
                else LuaFunctionAssignment(slot, adapter.parameters, adapter.body, isVararg = true)
            }
            is IrProperty -> {
                // Keep the public key absent so every read and write reaches the same guarded Kotlin storage.
                val matches = LuaBinaryOperation(LuaBinaryOperator.EQ, key, literal)
                val read = LuaCall(implementation(requireNotNull(declaration.getter)), emptyList())
                reads += LuaIf(matches, LuaBlock(emptyList(), LuaReturn(read)))
                val setter = declaration.publicSetter
                val write = if (setter != null) LuaCall(implementation(setter), listOf(value))
                else LuaCall(LuaBuiltIns.error, listOf(LuaStringLiteral("Read-only property '$name'".encodeToByteArray())))
                writes += LuaIf(matches, LuaBlock(emptyList(), LuaReturn(write)))
            }
        }
    }
    if (reads.isNotEmpty()) {
        val meta = LuaName("exportMT")
        val self = LuaName("self")
        fun hook(name: String) = LuaIndex(meta, LuaStringLiteral(name.encodeToByteArray()))
        bindings += LuaLocalVariable(meta, LuaEmptyTable)
        bindings += LuaFunctionAssignment(hook("__index"), listOf(self, key), LuaBlock(reads))
        writes += LuaCallStatement(LuaCall(LuaBuiltIns.rawset, listOf(self, key, value)))
        bindings += LuaFunctionAssignment(hook("__newindex"), listOf(self, key, value), LuaBlock(writes))
        bindings += LuaCallStatement(LuaCall(LuaBuiltIns.setmetatable, listOf(table, meta)))
    }
    return LuaBlock(bindings, LuaReturn(table))
}

internal class ExportAdapter(val parameters: List<LuaName>, val body: LuaBlock)

/** KL-036. Only @LuaOverloads permits omitting non-trailing defaults. A supplied nil occupies one position. */
internal fun exportAdapter(
    function: IrFunction,
    implementation: LuaName,
    defaultProvider: (IrValueParameter) -> LuaName,
    prefix: List<LuaName> = emptyList(),
): ExportAdapter? {
    val parameters = function.parameters
    val trailing = parameters.indexOfLast { it.defaultValue == null } + 1
    val first = if (function.hasAnnotation(luaOverloads)) parameters.takeWhile { it.defaultValue == null }.size else trailing
    if (first == parameters.size) return null

    val arguments = parameters.indices.map { LuaName("arg$it") }
    val count = LuaName("count")
    val body = buildList {
        add(LuaLocalVariable(count, LuaCall(LuaBuiltIns.select, listOf(LuaStringLiteral("#".encodeToByteArray()), LuaVararg))))
        val optional = arguments.drop(first)
        for (argument in optional) add(LuaLocalVariable(argument, LuaNilLiteral))
        add(LuaMultipleAssignment(optional, LuaVararg))
        // Each shorter signature removes the rightmost remaining default.
        // Rebind required slots before evaluating any provider that may read them.
        val supplied = optional.toMutableList()
        for (index in parameters.lastIndex downTo first) {
            if (parameters[index].defaultValue == null) continue
            supplied.removeAt(index - first)
            if (index >= trailing) continue
            val matches = LuaBinaryOperation(LuaBinaryOperator.EQ, count, LuaIntegerLiteral(supplied.size.toLong()))
            add(LuaIf(matches, LuaBlock(listOf(LuaMultipleAssignment(supplied.toList(), LuaVararg)))))
        }
        var minimum = supplied.size.toLong()
        for (index in first until parameters.size) {
            if (parameters[index].defaultValue == null) continue
            val missing = LuaBinaryOperation(LuaBinaryOperator.LE, count, LuaIntegerLiteral(minimum++))
            val default = LuaCall(defaultProvider(parameters[index]), arguments.take(index))
            add(LuaIf(missing, LuaBlock(listOf(LuaAssignment(arguments[index], default)))))
        }
    }
    // Tail position preserves both dynamic multiple results and a Unit function's zero results.
    val block = LuaBlock(body, LuaReturn(LuaCall(implementation, prefix + arguments)))
    return ExportAdapter(prefix + arguments.take(first), block)
}
