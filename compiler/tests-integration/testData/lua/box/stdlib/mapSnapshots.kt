fun box(): String {
    if (!emptyMap<String, Int>().isEmpty() || !mapOf<Int, Int>().isEmpty()) return "empty"
    if (mapOf("k" to 1)["k"] != 1 || hashMapOf("k" to 2)["k"] != 2) return "singleton"
    val pairs = arrayOf<Pair<String?, Int?>>("a" to 1, null to 2, "a" to 3, "b" to null)
    val fromArray = pairs.toMap()
    if (fromArray.size != 3 || fromArray["a"] != 3 || fromArray[null] != 2) return "duplicates"
    if (!fromArray.containsKey("b") || fromArray["b"] != null) return "null value"
    if (fromArray.keys.joinToString() != "a, null, b") return "order"
    val fromList = pairs.asList().toMap()
    val fromSequence = pairs.asSequence().constrainOnce().toMap()
    if (fromList != fromArray || fromSequence != fromArray) return "pair sources"

    val destination = linkedMapOf<String?, Int?>("head" to 0)
    if (pairs.toMap(destination) !== destination) return "array destination"
    if (pairs.asList().toMap(destination) !== destination) return "list destination"
    if (pairs.asSequence().toMap(destination) !== destination) return "sequence destination"
    if (fromArray.toMap(destination) !== destination || destination.keys.joinToString() != "head, a, null, b")
        return "map destination"
    val snapshot = destination.toMap()
    val mutable = snapshot.toMutableMap()
    destination["head"] = 4
    mutable["head"] = 5
    if (snapshot["head"] != 0 || mutable["head"] != 5 || destination["head"] != 4) return "copies"
    val single = mutableMapOf("x" to 1)
    val copy = single.toMap()
    single["x"] = 9
    if (copy["x"] != 1 || sequenceOf("k" to 3).toMap()["k"] != 3) return "single copies"
    if (!emptySequence<Pair<Int, Int>>().toMap().isEmpty() || !emptyList<Pair<Int, Int>>().toMap().isEmpty())
        return "empty copies"
    return "OK"
}
