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
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.impl.ModuleDescriptorImpl
import org.jetbrains.kotlin.ir.IrBuiltIns
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrAnnotation
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrClassReference
import org.jetbrains.kotlin.ir.expressions.IrConstructorCall
import org.jetbrains.kotlin.ir.expressions.IrDelegatingConstructorCall
import org.jetbrains.kotlin.ir.expressions.IrGetEnumValue
import org.jetbrains.kotlin.ir.expressions.IrGetObjectValue
import org.jetbrains.kotlin.ir.expressions.IrRichFunctionReference
import org.jetbrains.kotlin.ir.expressions.IrRichPropertyReference
import org.jetbrains.kotlin.ir.symbols.IrClassSymbol
import org.jetbrains.kotlin.ir.symbols.IrConstructorSymbol
import org.jetbrains.kotlin.ir.symbols.IrEnumEntrySymbol
import org.jetbrains.kotlin.ir.symbols.IrFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrPropertySymbol
import org.jetbrains.kotlin.ir.symbols.IrSimpleFunctionSymbol
import org.jetbrains.kotlin.ir.symbols.IrSymbol
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.util.IdSignature
import org.jetbrains.kotlin.ir.util.SimpleTypeRemapper
import org.jetbrains.kotlin.ir.util.SymbolRemapper
import org.jetbrains.kotlin.ir.util.SymbolTable
import org.jetbrains.kotlin.ir.util.classId
import org.jetbrains.kotlin.ir.util.constructors
import org.jetbrains.kotlin.ir.util.functions
import org.jetbrains.kotlin.ir.util.hasAnnotation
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
    intrinsicFunctions: Set<IrSimpleFunctionSymbol>,
) : KotlinIrLinker(configuration, createSymbolTable(builtIns)) {
    override val irMangler: LuaManglerIr = LuaManglerIr
    override val fakeOverrideBuilder: IrLinkerFakeOverrideProvider =
        IrLinkerFakeOverrideProvider(this, symbolTable, irMangler, emptyMap(), partialLinkageSupport)

    private val signatures = GlobalDeclarationTable(irMangler)
    private fun signature(declaration: IrDeclaration): IdSignature =
        signatures.computeSignatureByDeclaration(declaration, compatibleMode = false, recordInSignatureClashDetector = false)

    private fun IdSignature.CommonSignature.withoutExpect(): IdSignature.CommonSignature {
        val ordinaryMask = mask and IdSignature.Flags.IS_EXPECT.encode(true).inv()
        return IdSignature.CommonSignature(packageFqName, declarationFqName, id, ordinaryMask, description)
    }

    // FIR stubs use the concrete owner, while the linker can copy the expect
    // flag from a common metadata supertype onto a reconstructed fake override.
    private fun IdSignature.withoutExpect(): IdSignature = when (this) {
        is IdSignature.CommonSignature -> withoutExpect()
        is IdSignature.AccessorSignature -> IdSignature.AccessorSignature(propertySignature.withoutExpect(), accessorSignature.withoutExpect())
        else -> this
    }

    // FIR already owns the symbols for compiler-provided types. Loading a
    // second copy from the runtime KLIB breaks symbol-based intrinsic lookup.
    private val intrinsicDeclarations = with(StandardClassIds) {
        (primitiveTypes + unsignedTypes + elementTypeByPrimitiveArrayType.keys + elementTypeByUnsignedArrayType.keys +
                listOf(Array, Any, Unit, Nothing, Annotation, KCallable, KFunction) +
                listOf(KProperty, KProperty0, KProperty1, KProperty2, KMutableProperty, KMutableProperty0, KMutableProperty1, KMutableProperty2))
            .mapTo(mutableSetOf<IdSignature>()) { it.toIdSignature() } + intrinsicFunctions.map { signature(it.owner) }
    }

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
        ) {
            // Fake overrides of common metadata methods may inherit the expect flag.
            // The enclosing Lua class itself is a regular declaration.
            private fun ownerSignature(signature: IdSignature): IdSignature? {
                val top = signature.topLevelSignature() as? IdSignature.CommonSignature ?: return null
                val flag = IdSignature.Flags.IS_EXPECT
                if (top.id != null || !flag.decode(top.mask)) return null
                return top.withoutExpect().takeIf { super.contains(it) }
            }

            override fun contains(idSig: IdSignature): Boolean =
                idSig.topLevelSignature().withoutExpect() !in intrinsicDeclarations && (super.contains(idSig) || ownerSignature(idSig) != null)

            override fun tryDeserializeIrSymbol(idSig: IdSignature, symbolKind: BinarySymbolData.SymbolKind): IrSymbol? {
                super.tryDeserializeIrSymbol(idSig, symbolKind)?.let { return it }
                // Common stdlib bodies can call an expect constructor. Constructors
                // cannot be fake overrides, so resolve the exact concrete overload.
                if (symbolKind == BinarySymbolData.SymbolKind.CONSTRUCTOR_SYMBOL && ownerSignature(idSig) != null) {
                    return super.tryDeserializeIrSymbol(idSig.withoutExpect(), symbolKind)
                }
                if (symbolKind != BinarySymbolData.SymbolKind.FUNCTION_SYMBOL || idSig == idSig.topLevelSignature()) return null
                val owner = ownerSignature(idSig) ?: return null
                super.tryDeserializeIrSymbol(owner, BinarySymbolData.SymbolKind.CLASS_SYMBOL)
                return referenceDeserializedSymbol(symbolTable, null, symbolKind, idSig)
            }
        }
    }

    private val runtimeSymbols = mutableMapOf<IrSimpleFunctionSymbol, IrSimpleFunctionSymbol>()

    fun linkedFunction(symbol: IrSimpleFunctionSymbol): IrSimpleFunctionSymbol? = runtimeSymbols[symbol]

    class LinkedModules(val main: IrModuleFragment, val dependencies: List<IrModuleFragment>)

    fun link(
        module: IrModuleFragment,
        libraries: List<KotlinLibrary>,
        included: KotlinLibrary?,
        runtimeClasses: List<ClassId>,
        entryPoints: (IrModuleFragment) -> List<IrSimpleFunctionSymbol>,
        runtimeFunctions: (List<IrModuleFragment>) -> List<IrSimpleFunctionSymbol>,
    ): LinkedModules {
        var main = module
        val dependencies = libraries.filter { it.ir != null }.mapNotNull { library ->
            val descriptor = ModuleDescriptorImpl(
                Name.special("<${library.uniqueName}>"), LockBasedStorageManager("Lua KLIB"), DefaultBuiltIns.Instance
            )
            if (library == included) {
                // Main functions and exports have no incoming references from source IR.
                main = deserializeFullModule(descriptor, library)
                null
            } else deserializeIrModuleHeader(descriptor, library)
        }
        for (classId in runtimeClasses) {
            getSymbolAndPutIntoQueue(classId.toIdSignature(), TopLevelSymbolKind.CLASS_SYMBOL)
        }
        // Common metadata provides FIR declarations but no serialized built-in bodies.
        deserializeIrModuleHeader(DefaultBuiltIns.Instance.builtInsModule, libraries.first { it.ir == null })
        // FIR creates external stubs for library classes. Queue their top-level declarations
        // before resolving individual constructors, accessors and methods by signature.
        val classes = mutableMapOf<IrClassSymbol, IrClassSymbol>()
        val nested = mutableSetOf<IrClassSymbol>()
        val classRemapper = object : SymbolRemapper.Empty() {
            override fun getReferencedClass(symbol: IrClassSymbol): IrClassSymbol {
                val root = symbol.owner.outermostClass()
                if (root.parent !is IrExternalPackageFragment) return symbol
                val linked = classes.getOrPut(root.symbol) {
                    getSymbolAndPutIntoQueue(signature(root), TopLevelSymbolKind.CLASS_SYMBOL) as? IrClassSymbol ?: root.symbol
                }
                if (symbol == root.symbol) return linked
                nested += symbol
                return symbol
            }
        }
        module.remapTypes(SimpleTypeRemapper(classRemapper))
        module.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitClass(declaration: IrClass) {
                for (annotation in declaration.associatedObjectAnnotations()) {
                    classRemapper.getReferencedClass(annotation.classSymbol)
                    val reference = annotation.argumentMapping.values.singleOrNull() as? IrClassReference ?: continue
                    (reference.symbol as? IrClassSymbol)?.let(classRemapper::getReferencedClass)
                }
                super.visitClass(declaration)
            }

            // Reflection targets are independent of the calls inside reference adapters.
            override fun visitRichFunctionReference(expression: IrRichFunctionReference) {
                val target = expression.reflectionTargetSymbol?.owner
                if (target != null && target.parent is IrExternalPackageFragment) {
                    val linked = getSymbolAndPutIntoQueue(signature(target), TopLevelSymbolKind.FUNCTION_SYMBOL)
                    if (linked is IrFunctionSymbol) expression.reflectionTargetSymbol = linked
                }
                expression.acceptChildrenVoid(this)
            }

            override fun visitRichPropertyReference(expression: IrRichPropertyReference) {
                val target = (expression.reflectionTargetSymbol as? IrPropertySymbol)?.owner
                if (target != null && target.parent is IrExternalPackageFragment) {
                    val linked = getSymbolAndPutIntoQueue(signature(target), TopLevelSymbolKind.PROPERTY_SYMBOL)
                    if (linked is IrPropertySymbol) expression.reflectionTargetSymbol = linked
                }
                expression.acceptChildrenVoid(this)
            }

            override fun visitCall(expression: IrCall) {
                val target = expression.symbol.owner
                if (target.parent is IrExternalPackageFragment) {
                    val symbol = getSymbolAndPutIntoQueue(signature(target), TopLevelSymbolKind.FUNCTION_SYMBOL)
                    if (symbol is IrSimpleFunctionSymbol) expression.symbol = symbol
                } else if (target.isStaticMethodOfClass) {
                    // A static call has no receiver type to make its declaring class reachable.
                    classRemapper.getReferencedClass((target.parent as IrClass).symbol)
                }
                expression.acceptChildrenVoid(this)
            }
        })
        deserializeAllReachableTopLevels()
        // Registration is synthesized during lowering. Its callees must participate in
        // the same runtime dependency analysis as calls already present in source IR.
        val roots = entryPoints(main)
        if (roots.isNotEmpty()) {
            for (root in roots) getSymbolAndPutIntoQueue(signature(root.owner), TopLevelSymbolKind.FUNCTION_SYMBOL)
            deserializeAllReachableTopLevels()
        }
        // Inspect reachable dependency bodies as well as the entry module before
        // queuing helpers that have no explicit IR references before lowering.
        for (stub in runtimeFunctions(dependencies + main)) {
            val symbol = getSymbolAndPutIntoQueue(signature(stub.owner), TopLevelSymbolKind.FUNCTION_SYMBOL)
            if (symbol is IrSimpleFunctionSymbol) runtimeSymbols[stub] = symbol
        }
        linkPrimitiveCompanions(dependencies + main)
        deserializeAllReachableTopLevels()
        postProcess(builtIns, inOrAfterLinkageStep = true)
        // Nested declarations share the enclosing class's top-level KLIB record.
        for (symbol in nested) {
            val parent = classes.getValue(symbol.owner.outermostClass().symbol)
            val target = signature(symbol.owner)
            classes[symbol] = parent.owner.nestedClasses().firstOrNull { signature(it) == target }?.symbol ?: symbol
        }
        if (nested.isNotEmpty()) {
            module.remapTypes(SimpleTypeRemapper(object : SymbolRemapper.Empty() {
                override fun getReferencedClass(symbol: IrClassSymbol): IrClassSymbol = classes[symbol] ?: symbol
            }))
        }
        bindClassMembers(module, dependencies, classes)
        return LinkedModules(main, dependencies)
    }

    // As in JS PrimitiveCompanionLowering, the compiler-owned primitive and its
    // companion value have different implementations. Remap only the companion
    // in both source and reachable library bodies, keeping intrinsic accessors intact.
    private fun linkPrimitiveCompanions(modules: List<IrModuleFragment>) {
        val companions = mutableMapOf<IrClassSymbol, IrClassSymbol>()
        val remapper = SimpleTypeRemapper(object : SymbolRemapper.Empty() {
            override fun getReferencedClass(symbol: IrClassSymbol): IrClassSymbol {
                if (!symbol.owner.isCompanion) return symbol
                val primitive = (symbol.owner.parent as? IrClass)?.classId ?: return symbol
                if (primitive !in StandardClassIds.primitiveTypes && primitive !in StandardClassIds.unsignedTypes) return symbol
                return companions.getOrPut(symbol) {
                    val name = Name.identifier(primitive.shortClassName.asString() + "CompanionObject")
                    val id = ClassId(FqName("kotlin.lua.internal"), name)
                    getSymbolAndPutIntoQueue(id.toIdSignature(), TopLevelSymbolKind.CLASS_SYMBOL) as? IrClassSymbol ?: symbol
                }
            }
        })
        for (module in modules) module.remapTypes(remapper)
        if (companions.isEmpty()) return
        val visitor = object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitGetObjectValue(expression: IrGetObjectValue) {
                expression.symbol = companions[expression.symbol] ?: expression.symbol
            }
        }
        for (module in modules) module.acceptChildrenVoid(visitor)
    }

    // Annotations are outside IrClass.acceptChildren. Link both the key and the object
    // so class literals from a dependency use the same symbols as the annotation.
    private fun IrClass.associatedObjectAnnotations(): List<IrAnnotation> =
        annotations.filter { it.classSymbol.owner.hasAnnotation(FqName("kotlin.reflect.AssociatedObjectKey")) }

    private fun IrClass.outermostClass(): IrClass = (parent as? IrClass)?.outermostClass() ?: this

    private fun IrClass.nestedClasses(): Sequence<IrClass> = sequence {
        for (declaration in declarations) if (declaration is IrClass) {
            yield(declaration)
            yieldAll(declaration.nestedClasses())
        }
    }

    private fun MutableMap<IdSignature, IrSymbol>.registerProperty(property: IrProperty) {
        this[signature(property)] = property.symbol
        property.getter?.let { this[signature(it)] = it.symbol }
        property.setter?.let { this[signature(it)] = it.symbol }
    }

    // Wait for the linker's fake overrides. A source class may inherit a method from an
    // indirect supertype which never occurs explicitly in any type in the source module.
    private fun bindClassMembers(
        module: IrModuleFragment,
        dependencies: List<IrModuleFragment>,
        classes: Map<IrClassSymbol, IrClassSymbol>,
    ) {
        val members = mutableMapOf<IdSignature, IrSymbol>()
        fun register(member: IrDeclaration) {
            val signature = signature(member)
            members[signature] = member.symbol
            if (member is IrOverridableDeclaration<*> && member.isFakeOverride && with(signature) { IdSignature.Flags.IS_EXPECT.test() }) {
                members.putIfAbsent(signature.withoutExpect(), member.symbol)
            }
        }

        val linkedClasses = dependencies.asSequence()
            .flatMap { it.files }
            .flatMap { it.declarations }
            .filterIsInstance<IrClass>()
            // Members of private top-level classes are local to their KLIB file.
            // Their signatures cannot be used to match external stubs.
            .filterNot { it.visibility == DescriptorVisibilities.PRIVATE }
            .flatMap { sequenceOf(it) + it.nestedClasses() }
        for (klass in linkedClasses) {
            for (declaration in klass.declarations) {
                when (declaration) {
                    is IrEnumEntry, is IrFunction -> register(declaration)
                    is IrProperty -> {
                        register(declaration)
                        declaration.getter?.let(::register)
                        declaration.setter?.let(::register)
                    }
                    else -> Unit
                }
            }
        }
        if (members.isEmpty()) return
        fun linked(declaration: IrDeclaration): IrSymbol? {
            val owner = declaration.parent as? IrClass ?: return null
            if (owner.outermostClass().parent !is IrExternalPackageFragment) return null
            return members[signature(declaration)]
        }

        module.acceptChildrenVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) = element.acceptChildrenVoid(this)

            override fun visitRichFunctionReference(expression: IrRichFunctionReference) {
                expression.reflectionTargetSymbol?.let {
                    expression.reflectionTargetSymbol = linked(it.owner) as? IrFunctionSymbol ?: it
                }
                expression.acceptChildrenVoid(this)
            }

            override fun visitRichPropertyReference(expression: IrRichPropertyReference) {
                val property = expression.reflectionTargetSymbol as? IrPropertySymbol
                if (property != null) expression.reflectionTargetSymbol = linked(property.owner) as? IrPropertySymbol ?: property
                expression.acceptChildrenVoid(this)
            }

            override fun visitSimpleFunction(declaration: IrSimpleFunction) {
                declaration.overriddenSymbols = declaration.overriddenSymbols.map { linked(it.owner) as? IrSimpleFunctionSymbol ?: it }
                declaration.acceptChildrenVoid(this)
            }

            override fun visitProperty(declaration: IrProperty) {
                declaration.overriddenSymbols = declaration.overriddenSymbols.map { linked(it.owner) as? IrPropertySymbol ?: it }
                declaration.acceptChildrenVoid(this)
            }

            override fun visitClass(declaration: IrClass) {
                for (annotation in declaration.associatedObjectAnnotations()) annotation.accept(this, null)
                super.visitClass(declaration)
            }

            override fun visitClassReference(expression: IrClassReference) {
                // remapTypes updates classType but not the independent class literal symbol.
                expression.symbol = classes[expression.symbol] ?: expression.symbol
            }

            override fun visitGetEnumValue(expression: IrGetEnumValue) {
                expression.symbol = linked(expression.symbol.owner) as? IrEnumEntrySymbol ?: expression.symbol
            }

            override fun visitGetObjectValue(expression: IrGetObjectValue) {
                expression.symbol = classes[expression.symbol] ?: expression.symbol
            }

            override fun visitConstructorCall(expression: IrConstructorCall) {
                expression.symbol = linked(expression.symbol.owner) as? IrConstructorSymbol ?: expression.symbol
                expression.acceptChildrenVoid(this)
            }

            override fun visitDelegatingConstructorCall(expression: IrDelegatingConstructorCall) {
                expression.symbol = linked(expression.symbol.owner) as? IrConstructorSymbol ?: expression.symbol
                expression.acceptChildrenVoid(this)
            }

            override fun visitCall(expression: IrCall) {
                expression.symbol = linked(expression.symbol.owner) as? IrSimpleFunctionSymbol ?: expression.symbol
                expression.superQualifierSymbol?.let { expression.superQualifierSymbol = classes[it] ?: it }
                expression.acceptChildrenVoid(this)
            }
        })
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
            if (type != null && type.owner.visibility != DescriptorVisibilities.PRIVATE) {
                // Companion constants such as Long.MIN_VALUE share the outer class's
                // top-level signature, but their getters belong to the nested class.
                for (klass in sequenceOf(type.owner) + type.owner.nestedClasses()) {
                    symbols[signature(klass)] = klass.symbol
                    for (constructor in klass.symbol.constructors) {
                        symbols[signature(constructor.owner)] = constructor
                    }
                    for (function in klass.symbol.functions) {
                        symbols[signature(function.owner)] = function
                    }
                    // Annotation arguments in linked bindings can name metadata-only enum entries.
                    for (entry in klass.declarations.filterIsInstance<IrEnumEntry>()) {
                        symbols[signature(entry)] = entry.symbol
                    }
                    // Property accessors such as Array.size are not in IrClass.functions.
                    for (property in klass.declarations.filterIsInstance<IrProperty>()) {
                        symbols.registerProperty(property)
                    }
                }
            } else {
                val callableId = CallableId(pkg, name)
                for (property in finder.findProperties(callableId)) {
                    if (property.owner.visibility != DescriptorVisibilities.PRIVATE) symbols.registerProperty(property.owner)
                }
                for (function in finder.findFunctions(callableId)) {
                    if (function.owner.visibility != DescriptorVisibilities.PRIVATE) symbols[signature(function.owner)] = function
                }
            }
            // Libraries built against common metadata can retain an expect owner
            // even when the consumer sees the actual built-in declaration.
            return symbols[idSig] ?: symbols[idSig.withoutExpect()].takeIf {
                idSig.topLevelSignature().withoutExpect() in intrinsicDeclarations
            }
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
