package com.a1.generator

class Scene(val text: String, val img: String?, val emotion: String) {
    var pcm: ShortArray = ShortArray(0)
}

object ScriptParser {
    private val emotions = setOf("khush", "gussa", "udaas", "hairan", "normal")

    /**
     * Scenes are separated by a blank line.
     * Tags: [img: space galaxy]  [khush] [gussa] [udaas] [hairan] [normal]
     */
    fun parse(text: String): List<Scene> {
        val out = mutableListOf<Scene>()
        for (block in text.trim().split(Regex("\\n\\s*\\n"))) {
            val b = block.trim()
            if (b.isEmpty()) continue
            var img: String? = null
            var emotion = "normal"
            for (m in Regex("\\[(.*?)\\]").findAll(b)) {
                val tag = m.groupValues[1].trim()
                if (tag.lowercase().startsWith("img:")) img = tag.substring(4).trim()
                else if (tag.lowercase() in emotions) emotion = tag.lowercase()
            }
            val clean = b.replace(Regex("\\[.*?\\]"), "")
                .split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
            if (clean.isNotEmpty()) out.add(Scene(clean, img, emotion))
        }
        return out
    }
}
