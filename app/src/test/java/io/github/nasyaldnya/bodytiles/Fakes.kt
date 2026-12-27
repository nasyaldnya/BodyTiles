package io.github.nasyaldnya.bodytiles

import io.github.nasyaldnya.bodytiles.data.CredentialStore
import io.github.nasyaldnya.bodytiles.data.Credentials
import kotlinx.serialization.json.Json
import java.util.Base64

class MemoryStore(private var value: Credentials? = null) : CredentialStore {
    override fun read() = value
    override fun write(value: Credentials) { this.value = value }
    override fun update(value: Credentials) = (this.value?.session == value.session).also { if (it) this.value = value }
    override fun clear() { value = null }
}

fun jwt(expiresAtMillis: Long, tag: String = "a"): String {
    fun part(text: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())
    return part("""{"alg":"none"}""") + "." + part("""{"exp":${expiresAtMillis / 1000},"t":"$tag"}""") + ".x"
}

fun json(text: String) = Json.parseToJsonElement(text)
