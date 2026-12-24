/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua

import org.jetbrains.kotlin.backend.common.extensions.DeclarationFinder
import org.jetbrains.kotlin.backend.common.linkage.IrDeserializer.TopLevelSymbolKind
import org.jetbrains.kotlin.backend.common.overrides.IrLinkerFakeOverrideProvider
import org.jetbrains.kotlin.backend.common.serialization.*
import org.jetbrains.kotlin.backend.common.serialization.encodings.BinarySymbolData
import org.jetbrains.kotlin.builtins.DefaultBuiltIns
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.descriptors.impl.ModuleDescriptorImpl
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrConstructorCall
import org.jetbrains.kotlin.ir.expressions.IrFunctionAccessExpression
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.ir.util.SimpleTypeRemapper
import org.jetbrains.kotlin.ir.util.SymbolRemapper
import org.jetbrains.kotlin.ir.util.SymbolTable
import org.jetbrains.kotlin.ir.util.constructors
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.ir.util.remapTypes
import org.jetbrains.kotlin.ir.util.toIdSignature
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.library.KotlinAbiVersion
import org.jetbrains.kotlin.library.KotlinLibrary
import org.jetbrains.kotlin.library.components.ir
import org.jetbrains.kotlin.library.uniqueName
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.storage.LockBasedStorageManager

@OptIn(UnsafeDuringIrConstructionAPI::class)
class LuaIrLinker(
    configuration: CompilerConfiguration,
    private val builtIns: IrBuiltIns,
    private val finder: DeclarationFinder,
) : KotlinIrLinker(configuration, createSymbolTable(builtIns)) {
    override val irMangler: LuaManglerIr = LuaManglerIr
    override val fakeOverrideBuilder: IrLinkerFakeOverrideProvider =
        IrLinkerFakeOverrideProvider(this, symbolTable, irMangler, emptyMap(), partialLinkageSupport)

    private val signatures = GlobalDeclarationTable(irMangler)
    private fun signature(declaration: IrDeclaration): IdSignature =
        signatures.computeSignatureByDeclaration(declaration, compatibleMode = false, recordInSignatureClashDetector = false)

    override fun isBuiltInModule(module: IrModuleFragment): Boolean = false

    override fun createModuleDeserializer(
        moduleFragment: IrModuleFragment,
        klib: KotlinLibrary?,
        strategyResolver: (String) -> DeserializationStrategy,
    ): IrModuleDeserializer {
        val library = requireNotNull(klib)
        if (library.ir == null) return MetadataDeserializer(moduleFragment, library)
        return object : BasicIrModuleDeserializer(
            this, moduleFragment, library, strategyResolver, library.versions.abiVersion ?: KotlinAbiVersion.CURRENT
        ) {}
    }

    fun link(module: IrModuleFragment, libraries: List<KotlinLibrary>): List<IrModuleFragment> {
        val dependencies = libraries.filter { it.ir != null }.map { library ->
            val descriptor = ModuleDescriptorImpl(
                Name.special("<${library.uniqueName}>"), LockBasedStorageManager("Lua KLIB"), DefaultBuiltIns.Instance
            )
            deserializeIrModuleHeader(descriptor, library)
        }
        // Common metadata provides FIR declarations but no serialized built-in bodies.
        deserializeIrModuleHeader(DefaultBuiltIns.Instance.builtInsModule, libraries.first { it.ir == null })
        // FIR creates external stubs for library classes. Queue their top-level declarations
        // before resolving individual constructors, accessors and methods by signature.
        val classes = mutableMapOf<IrClassSymbol, IrClassSymbol>()
        module.remapTypes(SimpleTypeRemapper(object : SymbolRemapper.Empty() {
            override fun getReferencedClass(symbol: IrClassSymbol): IrClassSymbol {
                if (symbol.owner.parent !is IrExternalPackageFragment) return symbol
                return classes.getOrPut(symbol) {
                    getSymbolAndPutIntoQueue(signature(symbol.owner), TopLevelSymbolKind.CLASS_SYMBOL) as? IrClassSymbol ?: symbol
                }
            }
        }))
        val members = mutableListOf<IrFunctionAccessExpression>()
        module.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitFunctionAccess(expression: IrFunctionAccessExpression) {
                val owner = expression.symbol.owner.parent
                if (owner is IrClass && classes[owner.symbol]?.let { it != owner.symbol } == true) {
                    members += expression
                }
                expression.acceptChildrenVoid(this)
            }

            override fun visitCall(expression: IrCall) {
                val target = expression.symbol.owner
                if (target.parent is IrExternalPackageFragment) {
                    val symbol = getSymbolAndPutIntoQueue(signature(target), TopLevelSymbolKind.FUNCTION_SYMBOL)
                    if (symbol is IrSimpleFunctionSymbol) expression.symbol = symbol
                    expression.acceptChildrenVoid(this)
                    return
                }
                visitFunctionAccess(expression)
            }
        })
        deserializeAllReachableTopLevels()
        bindClassMembers(classes, members)
        postProcess(builtIns, inOrAfterLinkageStep = true)
        return dependencies
    }

    private fun bindClassMembers(classes: Map<IrClassSymbol, IrClassSymbol>, members: List<IrFunctionAccessExpression>) {
        val functions = mutableMapOf<IdSignature, IrFunction>()
        for ([stub, linked] in classes) {
            if (stub == linked) continue
            for (declaration in linked.owner.declarations) {
                when (declaration) {
                    is IrFunction -> functions[signature(declaration)] = declaration
                    is IrProperty -> {
                        declaration.getter?.let { functions[signature(it)] = it }
                        declaration.setter?.let { functions[signature(it)] = it }
                    }
                    else -> Unit
                }
            }
        }
        for (call in members) {
            val target = functions[signature(call.symbol.owner)] ?: continue
            when (call) {
                is IrConstructorCall -> call.symbol = (target as IrConstructor).symbol
                is IrCall -> call.symbol = (target as IrSimpleFunction).symbol
                else -> Unit
            }
        }
    }

    // Like the metadata module in JKlibIrLinker, reuse symbols from the compilation's
    // frontend for declarations that have metadata but no IR to deserialize.
    private inner class MetadataDeserializer(
        module: IrModuleFragment,
        override val klib: KotlinLibrary,
    ) : IrModuleDeserializer(module, KotlinAbiVersion.CURRENT) {
        private val symbols = builtIns.knownBuiltins.associateTo(mutableMapOf()) { declaration ->
            val symbol = (declaration as IrSymbolOwner).symbol
            (symbol.signature ?: signature(declaration)) to symbol
        }

        private fun resolve(idSig: IdSignature): IrSymbol? {
            symbols[idSig]?.let { return it }
            val public = idSig.asPublic() ?: return null
            val name = Name.guessByFirstCharacter(public.nameSegments.first())
            val pkg = public.packageFqName()
            val type = finder.findClass(ClassId(pkg, name))
            if (type != null) {
                symbols[signature(type.owner)] = type
                for (constructor in type.constructors) {
                    symbols[signature(constructor.owner)] = constructor
                }
                for (function in type.functions) {
                    symbols[signature(function.owner)] = function
                }
            } else {
                for (function in finder.findFunctions(CallableId(pkg, name))) {
                    symbols[signature(function.owner)] = function
                }
            }
            return symbols[idSig]
        }

        override fun getDefinedPackageNames(): Set<FqName>? = null
        override fun contains(idSig: IdSignature): Boolean = resolve(idSig) != null
        override fun tryDeserializeIrSymbol(idSig: IdSignature, symbolKind: BinarySymbolData.SymbolKind): IrSymbol? =
            resolve(idSig)?.takeIf { it.kind() == symbolKind }

        override fun deserializedSymbolNotFound(idSig: IdSignature): Nothing = error("Missing Kotlin metadata symbol $idSig")
    }
}

// KotlinIrLinker references these symbols eagerly, before loading any module headers.
// Common metadata has no IR definitions to bind them later.
@OptIn(UnsafeDuringIrConstructionAPI::class)
private fun createSymbolTable(builtIns: IrBuiltIns): SymbolTable =
    SymbolTable(signaturer = null, builtIns.irFactory).apply {
        declareClass(StandardClassIds.Any.toIdSignature(), { builtIns.anyClass }) { it.owner }
        declareClass(StandardClassIds.Unit.toIdSignature(), { builtIns.unitClass }) { it.owner }
        declareClass(StandardClassIds.Nothing.toIdSignature(), { builtIns.nothingClass }) { it.owner }
    }
