import kotlin.properties.Delegates

private class Owner {
    var required: String by Delegates.notNull()
    var alias by this::required
    var changes = ""
    var label: String? by Delegates.observable<String?>(null) { property, before, after ->
        changes += "${property.name}:$before->$after"
    }
    var score by Delegates.vetoable(0) { property, before, after ->
        check(property.name == "score")
        after > before
    }
}

fun box(): String {
    val owner = Owner()
    try {
        return owner.required
    } catch (e: IllegalStateException) {
        check(e.message == "Property required should be initialized before get.")
    }
    owner.label = "X"
    owner.label = null
    check(owner.changes == "label:null->Xlabel:X->null")
    owner.score = 2
    owner.score = 1
    check(owner.score == 2)
    owner.alias = "OK"
    return owner.required
}
