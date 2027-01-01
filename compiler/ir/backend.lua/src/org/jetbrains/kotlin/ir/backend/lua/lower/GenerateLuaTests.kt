/*
 * Copyright 2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.ir.backend.lua.lower

import org.jetbrains.kotlin.backend.common.ModuleLoweringPass
import org.jetbrains.kotlin.backend.common.compilationException
import org.jetbrains.kotlin.backend.common.lower.createIrBuilder
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.UNDEFINED_OFFSET
import org.jetbrains.kotlin.ir.backend.lua.LuaBackendContext
import org.jetbrains.kotlin.ir.builders.*
import org.jetbrains.kotlin.ir.builders.declarations.addFunction
import org.jetbrains.kotlin.ir.builders.declarations.addValueParameter
import org.jetbrains.kotlin.ir.builders.declarations.buildFun
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.impl.IrRichFunctionReferenceImpl
import org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI
import org.jetbrains.kotlin.ir.types.isUnit
import org.jetbrains.kotlin.ir.types.typeWith
import org.jetbrains.kotlin.ir.util.*
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name

private val test = FqName("kotlin.test.Test")
private val ignore = FqName("kotlin.test.Ignore")
private val before = FqName("kotlin.test.BeforeTest")
private val after = FqName("kotlin.test.AfterTest")

internal val LUA_TEST_MAIN by IrDeclarationOriginImpl.Synthetic

internal fun IrSimpleFunction.isLuaMain(): Boolean =
    origin == LUA_TEST_MAIN || !isExternal && name.asString() == "main" && parameters.isEmpty() && returnType.isUnit()

@OptIn(UnsafeDuringIrConstructionAPI::class)
private fun IrClass.containsTests(): Boolean =
    modality != Modality.ABSTRACT && !isExternal && !isExpect && declarations.any {
        it is IrSimpleFunction && it.hasAnnotation(test) || it is IrClass && it.containsTests()
    }

@OptIn(UnsafeDuringIrConstructionAPI::class)
internal fun IrModuleFragment.needsTestRunner(): Boolean =
    files.none { file -> file.declarations.any { it is IrSimpleFunction && it.isLuaMain() } } &&
            files.any { file -> file.declarations.any { it is IrClass && it.containsTests() } }

// Like JS TestGenerator, synthesize ordinary calls and closures before local declaration lowering.
// Only the executable module contributes tests. Library compilation leaves the annotations in IR.
@OptIn(UnsafeDuringIrConstructionAPI::class)
internal class GenerateLuaTests(private val context: LuaBackendContext, private val modules: List<IrModuleFragment>) : ModuleLoweringPass {
    private val unit = context.irBuiltIns.unitType
    private val suiteFunction by lazy { runtime("suite") }
    private val testFunction by lazy { runtime("test") }

    override fun lower(irModule: IrModuleFragment) {
        if (irModule !== modules.last() || !irModule.needsTestRunner()) return
        val suites = irModule.files.flatMap { it.declarations }.filterIsInstance<IrClass>().filter { it.containsTests() }
        val main = context.irFactory.addFunction(suites.first().file) {
            name = Name.identifier("main")
            origin = LUA_TEST_MAIN
            returnType = unit
            visibility = DescriptorVisibilities.PRIVATE
        }
        main.body = context.createIrBuilder(main.symbol).irBlockBody {
            // Test libraries predating argument support expose only the registration functions.
            findRuntime("configureTests")?.let { configure ->
                val args = main.addValueParameter("args", configure.parameters.single().type)
                +irCall(configure).apply { arguments[0] = irGet(args) }
            }
            for (suite in suites) +registerSuite(suite, main, suite.fqNameWhenAvailable!!.asString())
            +irCall(runtime("finishTests"))
        }
    }

    private fun findRuntime(name: String): IrSimpleFunction? = modules.asSequence().flatMap { it.files }
        .filter { it.packageFqName.asString() == "kotlin.test" }.flatMap { it.declarations }
        .filterIsInstance<IrSimpleFunction>().singleOrNull { it.name.asString() == name }

    private fun runtime(name: String): IrSimpleFunction = findRuntime(name)
        ?: compilationException("Missing kotlin.test.$name in the Kotlin/Lua test library", null)

    private fun registerSuite(klass: IrClass, parent: IrSimpleFunction, name: String): IrExpression =
        registration(parent, suiteFunction, name, klass.hasAnnotation(ignore)) { suite ->
            val methods = klass.declarations.filterIsInstance<IrSimpleFunction>()
            val setup = methods.filter { it.hasAnnotation(before) }
            val teardown = methods.filter { it.hasAnnotation(after) }
            for (member in klass.declarations) {
                if (member is IrClass && member.containsTests()) {
                    +registerSuite(member, suite, member.name.asString())
                }
                if (member !is IrSimpleFunction || !member.hasAnnotation(test)) continue
                +registration(suite, testFunction, member.name.asString(), member.hasAnnotation(ignore)) {
                    val receiver = irTemporary(instance(klass))
                    fun invoke(method: IrSimpleFunction): IrExpression {
                        if (!method.visible || method.nonDispatchParameters.isNotEmpty() || method.isSuspend ||
                            method.typeParameters.isNotEmpty() || !method.returnType.isUnit()
                        ) {
                            compilationException("Expected a public or internal parameterless non-suspend Unit method", method)
                        }
                        return irCall(method).apply { dispatchReceiver = irGet(receiver) }
                    }
                    for (method in setup) +invoke(method)
                    val call = invoke(member)
                    if (teardown.isEmpty()) +call
                    else +irTry(unit, call, emptyList(), irBlock {
                        for (method in teardown) +invoke(method)
                    })
                }
            }
        }

    private val IrDeclarationWithVisibility.visible: Boolean
        get() = visibility == DescriptorVisibilities.PUBLIC || visibility == DescriptorVisibilities.INTERNAL

    private fun IrBuilderWithScope.instance(klass: IrClass): IrExpression {
        if (!klass.visible) compilationException("Test class must be public or internal", klass)
        if (klass.isObject) return irGetObject(klass.symbol)
        val constructor = klass.constructors.firstOrNull { it.visible && it.parameters.size == if (klass.isInner) 1 else 0 }
            ?: compilationException("Test class needs a public or internal no-argument constructor", klass)
        return irCall(constructor).apply {
            if (klass.isInner) dispatchReceiver = instance(klass.parent as IrClass)
        }
    }

    private fun registration(
        parent: IrSimpleFunction,
        register: IrSimpleFunction,
        displayName: String,
        ignored: Boolean,
        body: IrBlockBodyBuilder.(IrSimpleFunction) -> Unit,
    ): IrExpression {
        val function = context.irFactory.buildFun {
            name = Name.identifier("${register.name} block")
            returnType = unit
            visibility = DescriptorVisibilities.LOCAL
        }
        function.parent = parent
        function.body = context.createIrBuilder(function.symbol).irBlockBody { body(function) }
        val functionClass = context.irBuiltIns.functionN(0)
        return with(context.createIrBuilder(parent.symbol)) {
            irCall(register).apply {
                arguments[0] = irString(displayName)
                arguments[1] = irBoolean(ignored)
                arguments[2] = IrRichFunctionReferenceImpl(
                    UNDEFINED_OFFSET, UNDEFINED_OFFSET, functionClass.typeWith(unit),
                    reflectionTargetSymbol = null,
                    overriddenFunctionSymbol = functionClass.selectSAMOverriddenFunction().symbol,
                    invokeFunction = function,
                    origin = null,
                    isRestrictedSuspension = false,
                )
            }
        }
    }
}
