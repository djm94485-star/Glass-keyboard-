package com.glasskeys.keyboard

/** Tiny built-in word list for the suggestion strip (prefix match, roughly by frequency). */
object Words {
    private val list: List<String> = (
        "the be to of and a in that have I it for not on with he as you do at this but his by from they we say her she or an will my one all would there their what so up out if about who get which go me when make can like time no just him know take people into year your good some could them see other than then now look only come its over think also back after use two how our work first well way even new want because any these give day most us is are was were been being am has had did does said made going went got really very much more many such here where why while should may might must shall hello hi thanks thank please yes okay ok sorry love great today tomorrow tonight morning night home phone call message send need help feel life friend friends family always never maybe still again another before between both through during without within against around because however though although whatever whenever wherever somewhere something someone everything everyone anything anyone nothing nobody little long right left big small old young high low next last same different important easy hard free happy sad busy ready sure late early soon already often together enough quite actually probably definitely absolutely beautiful wonderful awesome amazing keyboard glass liquid"
    ).split(" ").filter { it.isNotEmpty() }.distinct()

    private val starters = listOf("I", "The", "Hello")

    fun suggest(current: String): List<String> {
        if (current.isEmpty()) return starters
        val p = current.lowercase()
        val cap = current[0].isUpperCase()
        val matches = list.filter { it.startsWith(p, ignoreCase = true) && !it.equals(p, ignoreCase = true) }
            .take(3)
            .map { if (cap) it.replaceFirstChar { c -> c.uppercase() } else it }
        return if (matches.isEmpty()) listOf(current) else matches
    }
}
