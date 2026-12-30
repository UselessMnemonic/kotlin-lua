import kotlin.reflect.KTypeParameter
import kotlin.reflect.KTypeProjection
import kotlin.reflect.KVariance
import kotlin.reflect.typeOf

private inline fun <reified T> nested() = typeOf<Array<out T?>>()
private fun <T : Number> bound() = typeOf<List<T?>>().arguments.single().type!!

fun box(): String {
    val type = nested<String>()
    if (type != typeOf<Array<out String?>>() || type.hashCode() != typeOf<Array<out String?>>().hashCode()) return "identity"
    if (type.isMarkedNullable || type.classifier !== typeOf<Array<Int>>().classifier) return "classifier"
    val argument = type.arguments.single()
    if (argument.variance != KVariance.OUT || argument.type?.classifier !== String::class || !argument.type!!.isMarkedNullable) return "argument"
    val map = typeOf<Map<in Number, *>?>()
    if (!map.isMarkedNullable || map.arguments[0] != KTypeProjection.contravariant(typeOf<Number>())) return "variance"
    if (map.arguments[1] != KTypeProjection.STAR) return "star"
    if (map.toString() != "Map<in Number, *>?") return "names"
    val parameterType = bound<Int>()
    val parameter = parameterType.classifier as KTypeParameter
    if (!parameterType.isMarkedNullable || parameter.name != "T" || parameter.isReified) return "parameter"
    if (parameter.upperBounds.single() != typeOf<Number>()) return "bounds"
    return "OK"
}
