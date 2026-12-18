package vn.jarvis.memory

import kotlin.math.sqrt

// Sparse character trigrams and word counts, usable without an embedding model.
object Retrieval {
    private fun features(text:String):Map<String,Int> {
        val clean = text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+")," ").trim()
        return (clean.split(' ').filter { it.isNotBlank() }.map { "w$it" } + clean.windowed(3)).groupingBy { it }.eachCount()
    }
    fun score(query:String, item:String):Double {
        val a=features(query)
        val b=features(item)
        fun norm(v:Map<String,Int>) = sqrt(v.values.sumOf { it.toDouble()*it })
        val cosine = a.entries.sumOf { (k,v) -> v.toDouble()*(b[k]?:0) } / (norm(a)*norm(b)).coerceAtLeast(1.0)
        return cosine + if(query.isNotBlank() && item.contains(query,true)) 1.0 else 0.0
    }
    fun context(query:String, memories:List<String>):String = memories.map { score(query,it) to it }
        .filter { it.first > .10 }.sortedByDescending { it.first }.take(3)
        .joinToString("\n") { it.second.take(300) }
    fun summary(texts:List<String>):String {
        val sentences = texts.flatMap { it.split(Regex("[.!?。\\n]+")) }.map { it.trim() }.filter { it.length>5 }
        val center = sentences.joinToString(" ").take(8000)
        return sentences.distinct().take(100).sortedByDescending { score(center,it.take(300)) }
            .take(4).joinToString("\n") { "• "+it.take(180) }
    }
}
