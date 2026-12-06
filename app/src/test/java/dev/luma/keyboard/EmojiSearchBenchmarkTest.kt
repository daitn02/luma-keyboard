package dev.luma.keyboard

import dev.luma.keyboard.emoji.EmojiRepository
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Prints top results and per-keystroke timing; used for before/after numbers in docs/STATUS.md. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class EmojiSearchBenchmarkTest {
    @Test fun printTopResultsAndTiming() {
        repeat(2) { EmojiRepository.load(RuntimeEnvironment.getApplication()) }
        val loadStart=System.nanoTime()
        val repo=EmojiRepository.load(RuntimeEnvironment.getApplication())
        val loadMs=(System.nanoTime()-loadStart)/1e6
        val queries=listOf("tim","tym","cuoi","cười","khóc","khoc","khocs","haha","buon","buồn","ok","like","cam on","chuc mung","sinh nhat","ngu","gian","pho","ca phe","viet nam","heart","laugh","cry","sad","love","thumbs","fire","party","dog","cat")
        val lines=StringBuilder()
        for(q in queries) lines.append(q).append(" -> ").append(repo.search(q).take(8).joinToString(" ") { it.glyph }).append('\n')
        // Each keystroke re-runs the search: simulate typing every prefix of each query.
        val prefixes=queries.flatMap { q -> (1..q.length).map { q.take(it) } }
        repeat(3) { prefixes.forEach { repo.search(it) } }
        val runs=10;val start=System.nanoTime()
        repeat(runs) { prefixes.forEach { repo.search(it) } }
        val perKeystroke=(System.nanoTime()-start)/1000.0/(runs*prefixes.size)
        lines.append("avg per keystroke: %.1f us over %d prefixes; load+index %.1f ms".format(perKeystroke,prefixes.size,loadMs))
        java.io.File("build/emoji-search-benchmark.txt").writeText(lines.toString())
        println(lines)
    }
}
