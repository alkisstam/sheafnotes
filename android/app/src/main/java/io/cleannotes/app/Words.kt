package io.cleannotes.app

import java.security.MessageDigest

/** The web app's src/lib/words.ts: 32 key bytes as 24 BIP39 words, 11 bits each, the last 8 bits a checksum. */
object Words {
    private val list by lazy { Words::class.java.getResourceAsStream("/words.txt")!!.bufferedReader().readLines() }

    private fun bits(n: Int, size: Int) = n.toString(2).padStart(size, '0')

    fun new(): String = of(Crypto.random(32))

    fun of(entropy: ByteArray): String {
        val sum = MessageDigest.getInstance("SHA-256").digest(entropy)[0]
        return (entropy + sum).joinToString("") { bits(it.toInt() and 0xff, 8) }.chunked(11).joinToString(" ") { list[it.toInt(2)] }
    }

    /** The words in the form used as the password, or null if one is unknown or missing, or the checksum is wrong. */
    fun parse(text: String): String? {
        val words = Regex("[a-z]+").findAll(text.lowercase()).map { it.value }.toList()
        val found = words.map { list.indexOf(it) }
        if (found.size != 24 || -1 in found) return null
        val entropy = found.joinToString("") { bits(it, 11) }.take(256).chunked(8).map { it.toInt(2).toByte() }.toByteArray()
        return words.joinToString(" ").takeIf { it == of(entropy) }
    }
}
