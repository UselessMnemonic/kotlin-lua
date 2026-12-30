import kotlin.reflect.*

private object Parameter : KTypeParameter {
    override val name: String get() = "T"
    override val upperBounds: List<KType> get() = emptyList()
    override val variance: KVariance get() = KVariance.OUT
    override val isReified: Boolean get() = false
}

private object Type : KType {
    override val classifier: KClassifier get() = Parameter
    override val arguments: List<KTypeProjection> get() = emptyList()
    override val isMarkedNullable: Boolean get() = true
    override fun toString(): String = "T?"
}

fun box(): String {
    val type: KType = Type
    val parameter = type.classifier as KTypeParameter
    check(parameter.variance == KVariance.OUT && parameter.name == "T")
    check(parameter.upperBounds.isEmpty() && !parameter.isReified)
    check(type.arguments.isEmpty() && type.isMarkedNullable)
    check(KTypeProjection.STAR == KTypeProjection(null, null))
    check(KTypeProjection.STAR.toString() == "*")
    val projection = KTypeProjection.invariant(type)
    check(projection.type === type && projection.toString() == "T?")
    check(KTypeProjection.covariant(type).toString() == "out T?")
    check(KTypeProjection.contravariant(type).toString() == "in T?")
    check(projection.copy(variance = KVariance.OUT) == KTypeProjection.covariant(type))
    return "OK"
}
